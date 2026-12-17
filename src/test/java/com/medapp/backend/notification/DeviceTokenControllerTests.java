package com.medapp.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
class DeviceTokenControllerTests {

    private static final String BASE = "/api/v1/device-tokens";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DeviceTokenRepository devices;

    private User user;

    private record User(String accessToken, long id) {}

    @BeforeEach
    void setUp() throws Exception {
        devices.deleteAll();
        user = registerUser();
    }

    @AfterEach
    void removeDevices() {
        devices.deleteAll();
    }

    @Test
    void registerStoresTokenForTheAuthenticatedUser() throws Exception {
        register(user, "fcm-token:1", "ANDROID")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.platform").value("ANDROID"));

        DeviceToken device = devices.findByToken("fcm-token:1").orElseThrow();
        assertThat(device.getUserId()).isEqualTo(user.id());
        assertThat(device.getPlatform()).isEqualTo("ANDROID");
    }

    @Test
    void registeringTheSameTokenAgainKeepsOneRowAndRefreshesLastUsedAt() throws Exception {
        long id = idOf(register(user, "fcm-token:1", "ANDROID"));
        Instant firstUse = devices.findById(id).orElseThrow().getLastUsedAt();

        long secondId = idOf(register(user, "fcm-token:1", "ANDROID"));

        assertThat(secondId).isEqualTo(id);
        assertThat(devices.count()).isEqualTo(1);
        assertThat(devices.findById(id).orElseThrow().getLastUsedAt()).isAfter(firstUse);
    }

    @Test
    void registeringUnderAnotherUserMovesTheToken() throws Exception {
        long id = idOf(register(user, "fcm-token:1", "ANDROID"));
        User other = registerUser();

        register(other, "fcm-token:1", "IOS").andExpect(status().isOk());

        assertThat(devices.count()).isEqualTo(1);
        DeviceToken device = devices.findById(id).orElseThrow();
        assertThat(device.getUserId()).isEqualTo(other.id());
        assertThat(device.getPlatform()).isEqualTo("IOS");
        // The previous owner has lost access to it.
        unregister(user, id).andExpect(status().isNotFound());
    }

    @Test
    void userCanRegisterSeveralDevices() throws Exception {
        register(user, "fcm-token:1", "ANDROID").andExpect(status().isOk());
        register(user, "fcm-token:2", "WEB").andExpect(status().isOk());

        assertThat(devices.findTop20ByUserIdOrderByLastUsedAtDescIdDesc(user.id()))
                .hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"token\":\"t\"}",
                "{\"token\":\"t\",\"platform\":\"PAGER\"}",
                "{\"token\":\" \",\"platform\":\"IOS\"}"
            })
    void registerRejectsInvalidRequests(String body) throws Exception {
        mockMvc.perform(put(BASE)
                        .header("Authorization", "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());

        assertThat(devices.count()).isZero();
    }

    @Test
    void registerRejectsTokensLongerThanTheColumn() throws Exception {
        register(user, "t".repeat(512), "IOS").andExpect(status().isOk());
        register(user, "t".repeat(513), "IOS").andExpect(status().isBadRequest());
    }

    @Test
    void unregisterRemovesOnlyTheUsersOwnToken() throws Exception {
        long id = idOf(register(user, "fcm-token:1", "ANDROID"));

        unregister(registerUser(), id).andExpect(status().isNotFound());
        assertThat(devices.existsById(id)).isTrue();

        unregister(user, id).andExpect(status().isNoContent());
        assertThat(devices.existsById(id)).isFalse();
        unregister(user, id)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Device token " + id + " not found"));
    }

    @Test
    void requestsWithoutAccessTokenAreRejected() throws Exception {
        mockMvc.perform(put(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"t\",\"platform\":\"IOS\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(BASE + "/1")).andExpect(status().isUnauthorized());
    }

    private ResultActions register(User owner, String token, String platform) throws Exception {
        return mockMvc.perform(put(BASE)
                .header("Authorization", "Bearer " + owner.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"platform\":\"" + platform + "\"}"));
    }

    private ResultActions unregister(User owner, long id) throws Exception {
        return mockMvc.perform(delete(BASE + "/" + id).header("Authorization", "Bearer " + owner.accessToken()));
    }

    private User registerUser() throws Exception {
        String credentials = "{\"email\":\"" + UUID.randomUUID() + "@example.com\",\"password\":\"secret-password\"}";
        String accessToken = JsonPath.read(
                mockMvc.perform(post("/api/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(credentials))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.accessToken");
        String claims = new String(Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]));
        return new User(accessToken, Long.parseLong(JsonPath.read(claims, "$.sub")));
    }

    private static long idOf(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }
}
