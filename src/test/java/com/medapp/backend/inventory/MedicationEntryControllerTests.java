package com.medapp.backend.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
    void createRejectsMissingNameOrDate() throws Exception {
        create(token, """
                        {"name":" "}
                        """)
                .andExpect(status().isBadRequest());
        assertThat(entries.count()).isZero();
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
    void usersCannotChangeOrDeleteEntriesOfOthers() throws Exception {
        long id = idOf(create(token, BODY));
        String otherUser = registerUser();

        mockMvc.perform(put(BASE + "/" + id)
                        .header("Authorization", bearer(otherUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(BASE + "/" + id).header("Authorization", bearer(otherUser)))
                .andExpect(status().isNotFound());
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
        mockMvc.perform(get(BASE + "?sort=disposalDate&direction=desc").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("aspirin"))
                .andExpect(jsonPath("$[2].name").value("Magnesium"));
    }

    @Test
    void listRejectsUnknownSortParameters() throws Exception {
        mockMvc.perform(get(BASE + "?sort=comments").header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE + "?direction=up").header("Authorization", bearer(token)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void requestsWithoutTokenAreRejected() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    private static String entry(String name, String disposalDate) {
        return "{\"name\":\"" + name + "\",\"disposalDate\":\"" + disposalDate + "\",\"comments\":\"note\"}";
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
