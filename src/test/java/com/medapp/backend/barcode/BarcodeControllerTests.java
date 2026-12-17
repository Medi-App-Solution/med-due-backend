package com.medapp.backend.barcode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasEntry;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BarcodeControllerTests {

    private static final String PATH = "/api/v1/barcodes/lookup";
    private static final String UNKNOWN_EAN = "4006381333931";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = registerUser();
        deleteCatalog();
        store("7680123456781", "Dafalgan 500 mg");
    }

    @AfterEach
    void deleteCatalog() {
        // Other test classes share this database and may leave entries that use catalog rows.
        jdbc.update("DELETE FROM medication_user");
        jdbc.update("DELETE FROM medications WHERE gtin IS NOT NULL");
    }

    @Test
    void returnsNameAndDateOfGs1Code() throws Exception {
        lookup("]d2010768012345678117270331" + "10ABC\\u001d21SN42")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gtin").value("07680123456781"))
                .andExpect(jsonPath("$.name").value("Dafalgan 500 mg"))
                .andExpect(jsonPath("$.disposalDate").value("2027-03-31"))
                .andExpect(jsonPath("$.batch").value("ABC"))
                .andExpect(jsonPath("$.serial").value("SN42"));
    }

    @Test
    void returnsNameAndDateOfQrCodeWithDigitalLink() throws Exception {
        lookup("https://id.gs1.org/01/07680123456781/10/ABC/21/SN42?17=270331")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dafalgan 500 mg"))
                .andExpect(jsonPath("$.disposalDate").value("2027-03-31"))
                .andExpect(jsonPath("$.batch").value("ABC"))
                .andExpect(jsonPath("$.serial").value("SN42"));
    }

    @Test
    void explainsQrCodeOfTheLeaflet() throws Exception {
        expectError(lookup("https://www.swissmedicinfo.ch/"), 400, containsString("only a web link"));
    }

    @Test
    void returnsNameWithoutDateForEan() throws Exception {
        lookup("7680123456781")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dafalgan 500 mg"))
                .andExpect(jsonPath("$").value(hasEntry("disposalDate", null)));
    }

    @Test
    void returnsDateWithoutNameForUnknownMedicationAndStoresNothing() throws Exception {
        lookup("(01)0" + UNKNOWN_EAN + "(17)270331")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(hasEntry("name", null)))
                .andExpect(jsonPath("$.disposalDate").value("2027-03-31"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM medications WHERE gtin IS NOT NULL", Long.class))
                .isEqualTo(1);
    }

    @Test
    void returnsNotFoundForUnknownMedicationWithoutDate() throws Exception {
        expectError(
                lookup(UNKNOWN_EAN),
                404,
                startsWith("Medication with GTIN 0" + UNKNOWN_EAN + " not found and the barcode has no disposal date"));
    }

    @ParameterizedTest
    @CsvSource({
        "96385074, 96385074",
        "96385074, (01)00000096385074",
        "036000291452, 036000291452",
        "036000291452, 0036000291452",
        "0036000291452, 036000291452",
        "00036000291452, 036000291452",
        "07680123456798, 7680123456798",
        "17680123456788, 17680123456788",
    })
    void findsMedicationForEveryStoredGtinLength(String stored, String scanned) throws Exception {
        store(stored, "Stored");

        lookup(scanned).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Stored"));
    }

    @Test
    void doesNotMatchOtherPackagingLevel() throws Exception {
        lookup("17680123456788").andExpect(status().isNotFound());
    }

    @Test
    void sameGtinStoredTwiceInDifferentLengthsReturnsFirst() throws Exception {
        store("07680123456781", "Duplicate");

        lookup("7680123456781")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dafalgan 500 mg"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "hello",
                "7680123456782",
                "010768012345678117271345",
                "\\u0000",
                "\\ud800",
                "01\\u001d\\u001d",
                "(01)07680123456781(10)\\ud83d",
                "' OR 1=1 --",
                "٧٦٨٠١٢٣٤٥٦٧٨١",
            })
    void rejectsInvalidBarcodeWithMessage(String barcode) throws Exception {
        expectError(lookup(barcode), 400, notNullValue(String.class));
    }

    @Test
    void rejectsBlankMissingAndTooLongBarcode() throws Exception {
        expectError(lookup(" "), 400, containsString("barcode: must not be blank"));
        expectError(send("{}"), 400, containsString("barcode: must not be blank"));
        expectError(send("{\"barcode\":null}"), 400, containsString("barcode: must not be blank"));
        expectError(lookup("9".repeat(2049)), 400, containsString("barcode: size must be between"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "[]", "{\"barcode\":{}}", "{\"barcode\":\"01\u001D\"}"})
    void rejectsUnreadableBodyWithMessage(String body) throws Exception {
        expectError(
                send(body),
                400,
                anyOf(startsWith("Request body is missing or not valid JSON"), is("barcode: invalid value")));
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{\"barcode\":\"96385074\"}"))
                .andExpect(status().isUnauthorized());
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

    private void store(String gtin, String name) {
        jdbc.update("INSERT INTO medications (gtin, name) VALUES (?, ?)", gtin, name);
    }

    private ResultActions lookup(String barcode) throws Exception {
        return send("{\"barcode\":\"" + barcode + "\"}");
    }

    private ResultActions send(String body) throws Exception {
        return mockMvc.perform(post(PATH)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static void expectError(ResultActions result, int status, Matcher<String> message) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.error").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.message").value(message));
    }
}
