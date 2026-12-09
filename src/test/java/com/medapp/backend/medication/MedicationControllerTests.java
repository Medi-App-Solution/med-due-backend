package com.medapp.backend.medication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.medapp.backend.auth.User;
import com.medapp.backend.auth.UserRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MedicationControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MedicationRepository medicationRepository;

    @Autowired
    private MedicationEntryRepository medicationEntryRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token;
    private Long userId;

    @BeforeEach
    void setUp() throws Exception {
        medicationEntryRepository.deleteAll();
        medicationRepository.deleteAll();
        userRepository.deleteAll();
        User user = userRepository.save(new User(null, "owner@example.com", passwordEncoder.encode("password")));
        userId = user.getId();
        token = JsonPath.read(
                mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"email":"owner@example.com","password":"password"}
                                        """))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.accessToken");
        assertThat(userId).isNotNull();
    }

    @Test
    void createsMedicationAndLinksItToAuthenticatedUser() throws Exception {
        mockMvc.perform(post("/api/medications")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Pain Relief","disposalDate":"2030-05-01","comments":"Keep refrigerated"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Pain Relief"))
                .andExpect(jsonPath("$.disposalDate").value("2030-05-01"))
                .andExpect(jsonPath("$.comments").value("Keep refrigerated"));

        assertThat(medicationRepository.count()).isEqualTo(1);
        assertThat(medicationEntryRepository.findAll())
                .singleElement()
                .satisfies(entry -> {
                    assertThat(entry.getUserId()).isEqualTo(userId);
                    assertThat(entry.getMedication().getName()).isEqualTo("Pain Relief");
                    assertThat(entry.getDisposalDate()).isEqualTo(LocalDate.parse("2030-05-01"));
                });
    }

    @Test
    void createsMedicationWithoutOptionalComments() throws Exception {
        mockMvc.perform(post("/api/medications")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Vitamins","disposalDate":"2030-05-01"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.comments").doesNotExist());

        assertThat(medicationEntryRepository.findAll()).singleElement().satisfies(entry -> {
            assertThat(entry.getComments()).isNull();
        });
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/medications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Pain Relief","disposalDate":"2030-05-01"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidMedicationDetails() throws Exception {
        mockMvc.perform(post("/api/medications")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":" ","comments":"No date"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(medicationRepository.count()).isZero();
        assertThat(medicationEntryRepository.count()).isZero();
    }
}
