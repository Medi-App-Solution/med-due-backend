package com.medapp.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MedicationEntryControllerTests {

    private static final String BASE = "/api/v1/medications";
    private static final String BODY = """
            {"name":"Vitamin D3","disposalDate":"2027-12-31","comments":"Küchenschrank"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MedicationEntryRepository entries;

    @Autowired
    private MedicationRepository medications;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JwtDecoder jwtDecoder;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        entries.deleteAll();
        medications.deleteAll();
        token = registerUser();
    }

    @Test
    void createStoresEntry() throws Exception {
        create(token, BODY)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Vitamin D3"))
                .andExpect(jsonPath("$.disposalDate").value("2027-12-31"))
                .andExpect(jsonPath("$.comments").value("Küchenschrank"));

        assertThat(entries.count()).isEqualTo(1);
    }

    @Test
    void createLinksEntryToAuthenticatedUser() throws Exception {
        long id = idOf(create(token, BODY));

        assertThat(entries.findById(id).orElseThrow().getUserId()).isEqualTo(userIdOf(token));
    }

    @Test
    void commentsAreOptional() throws Exception {
        create(token, """
                        {"name":"Zink","disposalDate":"2027-12-31"}
                        """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comments").value(nullValue()));
    }

    @Test
    void acceptsValuesAtTheLengthLimits() throws Exception {
        create(token, json("a".repeat(255), "2027-12-31", "c".repeat(2000))).andExpect(status().isCreated());
    }

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                arguments("{}", "disposalDate: must not be null, name: must not be blank"),
                arguments(json("   ", "2027-12-31", "c"), "name: must not be blank"),
                arguments(json("\\u00a0\\t", "2027-12-31", "c"), "name: must not be blank"),
                arguments(json("a".repeat(256), "2027-12-31", "c"), "name: size must be between 0 and 255"),
                arguments(json("a\\u0000b", "2027-12-31", "c"), "name: must not contain NUL characters"),
                arguments(json("a", "2027-12-31", "x\\u0000y"), "comments: must not contain NUL characters"),
                arguments(json("a", "2027-12-31", "c".repeat(2001)), "comments: size must be between 0 and 2000"),
                arguments(json("a", "2027-02-30", "c"), "disposalDate: invalid value"),
                arguments(json("a", "soon", "c"), "disposalDate: invalid value"),
                arguments("{\"name\":\"a\",\"disposalDate\":12}", "disposalDate: invalid value"),
                arguments(json("a", "+10000-01-01", "c"), "disposalDate: year must be between 1900 and 9999"),
                arguments(json("a", "1899-12-31", "c"), "disposalDate: year must be between 1900 and 9999"),
                arguments(withGtin("a", "123"), "gtin: must have 8, 12, 13 or 14 digits"),
                arguments(withGtin("a", "40063813339311a"), "gtin: must have 8, 12, 13 or 14 digits"),
                arguments(withGtin("a", ""), "gtin: must have 8, 12, 13 or 14 digits"),
                arguments("{\"name\":{},\"disposalDate\":\"2027-12-31\"}", "name: invalid value"),
                arguments("{\"name\":", "Request body is missing or not valid JSON"),
                arguments("", "Request body is missing or not valid JSON"));
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    void createAndUpdateRejectInvalidBodies(String body, String message) throws Exception {
        long id = idOf(create(token, BODY));

        create(token, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(message));
        update(token, id, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));

        assertThat(entries.count()).isEqualTo(1);
    }

    @Test
    void rejectsNonNumericId() throws Exception {
        mockMvc.perform(delete(BASE + "/abc").header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("id: invalid value"));
    }

    @Test
    void renameLeavesCatalogMedicationAndOtherUsersUntouched() throws Exception {
        long catalogId = insertCatalogMedication();
        String otherUser = registerUser();
        long own = insertEntry(token, catalogId, "2027-03-31");
        insertEntry(otherUser, catalogId, "2027-03-31");

        update(token, own, json("My Ibu", "2027-03-31", "x"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("My Ibu"));

        assertThat(medications.findById(catalogId).orElseThrow().getName()).isEqualTo("Ibuprofen 400 mg");
        mockMvc.perform(get(BASE).header("Authorization", bearer(otherUser)))
                .andExpect(jsonPath("$[0].name").value("Ibuprofen 400 mg"));
    }

    @Test
    void manualEntriesNeverWriteToTheCatalog() throws Exception {
        long id = idOf(create(token, BODY).andExpect(jsonPath("$.gtin").value(nullValue())));
        update(token, id, json("Vitamin D", "2027-12-31", "x")).andExpect(status().isOk());

        assertThat(medications.count()).isZero();
        assertThat(entries.findById(id).orElseThrow().getMedication()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"4006381333931", "04006381333931"})
    void gtinLinksEntryToTheCatalog(String gtin) throws Exception {
        long catalogId = insertCatalogMedication();

        long id = idOf(create(token, withGtin("My Ibu", gtin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("My Ibu"))
                .andExpect(jsonPath("$.gtin").value("04006381333931")));

        assertThat(medications.count()).isEqualTo(1);
        assertThat(entries.findById(id).orElseThrow().getMedication().getId()).isEqualTo(catalogId);
        mockMvc.perform(get(BASE).header("Authorization", bearer(token)))
                .andExpect(jsonPath("$[0].name").value("My Ibu"))
                .andExpect(jsonPath("$[0].gtin").value("04006381333931"));
    }

    @Test
    void updateKeepsTheLinkUnlessAnotherGtinIsSent() throws Exception {
        insertCatalogMedication();
        long id = idOf(create(token, withGtin("Ibu", "4006381333931")));

        update(token, id, json("Renamed", "2027-03-31", "x"))
                .andExpect(jsonPath("$.name").value("Renamed"))
                .andExpect(jsonPath("$.gtin").value("04006381333931"));
        update(token, id, withGtin("Other", "4012345678901"))
                .andExpect(jsonPath("$.gtin").value(nullValue()));
        update(token, id, withGtin("Ibu", "4006381333931"))
                .andExpect(jsonPath("$.gtin").value("04006381333931"));
    }

    @Test
    void unknownGtinIsSavedWithoutLink() throws Exception {
        create(token, withGtin("Import", "4012345678901"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Import"))
                .andExpect(jsonPath("$.gtin").value(nullValue()));
    }

    @Test
    void twoPacksOfTheSameMedicationCanHaveTheSameDate() throws Exception {
        insertCatalogMedication();

        create(token, withGtin("Ibu", "4006381333931")).andExpect(status().isCreated());
        create(token, withGtin("Ibu", "4006381333931")).andExpect(status().isCreated());

        assertThat(entries.count()).isEqualTo(2);
    }

    @Test
    void deleteKeepsUnusedCatalogMedication() throws Exception {
        long catalogId = insertCatalogMedication();
        long id = insertEntry(token, catalogId, "2027-03-31");

        mockMvc.perform(delete(BASE + "/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());

        assertThat(medications.existsById(catalogId)).isTrue();
    }

    @Test
    void updateChangesNameDisposalDateAndComments() throws Exception {
        long id = idOf(create(token, BODY));

        mockMvc.perform(put(BASE + "/" + id)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Vitamin D","disposalDate":"2028-06-30","comments":"Kühlschrank"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Vitamin D"))
                .andExpect(jsonPath("$.disposalDate").value("2028-06-30"))
                .andExpect(jsonPath("$.comments").value("Kühlschrank"));

        mockMvc.perform(get(BASE).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Vitamin D"));
    }

    @Test
    void deleteRemovesEntry() throws Exception {
        long id = idOf(create(token, BODY));

        mockMvc.perform(delete(BASE + "/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());

        assertThat(entries.existsById(id)).isFalse();
    }

    @Test
    void foreignEntryLooksLikeAMissingOne() throws Exception {
        long id = idOf(create(token, BODY));
        String otherUser = registerUser();

        for (long unavailable : new long[] {id, id + 1000}) {
            String message = "Medication entry " + unavailable + " not found";
            update(otherUser, unavailable, BODY)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value(message));
            mockMvc.perform(delete(BASE + "/" + unavailable).header("Authorization", bearer(otherUser)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value(message));
        }
        mockMvc.perform(get(BASE).header("Authorization", bearer(otherUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        assertThat(entries.existsById(id)).isTrue();
    }

    @Test
    void listIsSortedByDisposalDateByDefault() throws Exception {
        create(token, entry("Zink", "2027-01-31"));
        create(token, entry("aspirin", "2028-01-31"));
        create(token, entry("Magnesium", "2026-01-31"));

        mockMvc.perform(get(BASE).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Magnesium"))
                .andExpect(jsonPath("$[1].name").value("Zink"))
                .andExpect(jsonPath("$[2].name").value("aspirin"))
                .andExpect(jsonPath("$[0].disposalDate").value("2026-01-31"))
                .andExpect(jsonPath("$[0].comments").value("note"));
    }

    @Test
    void listCanBeSortedByNameAndDirection() throws Exception {
        create(token, entry("Zink", "2027-01-31"));
        create(token, entry("aspirin", "2028-01-31"));
        create(token, entry("Magnesium", "2026-01-31"));

        mockMvc.perform(get(BASE + "?sort=name").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("aspirin"))
                .andExpect(jsonPath("$[2].name").value("Zink"));
        mockMvc.perform(get(BASE + "?sort=name&direction=desc").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Zink"))
                .andExpect(jsonPath("$[2].name").value("aspirin"));
        mockMvc.perform(get(BASE + "?sort=disposalDate&direction=desc").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("aspirin"))
                .andExpect(jsonPath("$[2].name").value("Magnesium"));
    }

    @Test
    void listRejectsUnknownSortParameters() throws Exception {
        mockMvc.perform(get(BASE + "?sort=comments").header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("sort: must be disposalDate or name"));
        mockMvc.perform(get(BASE + "?direction=up").header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("direction: must be asc or desc"));
    }

    @Test
    void requestsWithoutTokenAreRejected() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(put(BASE + "/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(BASE + "/1")).andExpect(status().isUnauthorized());
    }

    private static String entry(String name, String disposalDate) {
        return json(name, disposalDate, "note");
    }

    private static String json(String name, String disposalDate, String comments) {
        return "{\"name\":\"" + name + "\",\"disposalDate\":\"" + disposalDate + "\",\"comments\":\"" + comments
                + "\"}";
    }

    private static String withGtin(String name, String gtin) {
        return "{\"name\":\"" + name + "\",\"disposalDate\":\"2027-03-31\",\"gtin\":\"" + gtin + "\"}";
    }

    private long insertCatalogMedication() {
        jdbc.update("INSERT INTO medications (gtin, name) VALUES ('4006381333931', 'Ibuprofen 400 mg')");
        return medications.findAll().getFirst().getId();
    }

    private long insertEntry(String userToken, long medicationId, String disposalDate) {
        Medication medication = medications.findById(medicationId).orElseThrow();
        return entries.save(new MedicationEntry(
                        userIdOf(userToken), medication, medication.getName(), LocalDate.parse(disposalDate), null))
                .getId();
    }

    private Long userIdOf(String userToken) {
        return Long.valueOf(jwtDecoder.decode(userToken).getSubject());
    }

    private ResultActions update(String userToken, long id, String body) throws Exception {
        return mockMvc.perform(put(BASE + "/" + id)
                .header("Authorization", bearer(userToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions create(String userToken, String body) throws Exception {
        return mockMvc.perform(post(BASE)
                .header("Authorization", bearer(userToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String registerUser() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"secret-password\"}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return JsonPath.read(response, "$.accessToken");
    }

    private static long idOf(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private static String bearer(String userToken) {
        return "Bearer " + userToken;
    }
}
