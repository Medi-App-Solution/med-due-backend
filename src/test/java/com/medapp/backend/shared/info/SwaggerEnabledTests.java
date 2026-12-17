package com.medapp.backend.shared.info;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "SWAGGER_ENABLED=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SwaggerEnabledTests {

    @Autowired
    MockMvc mvc;

    @Test
    void servesSwaggerUiWithoutLogin() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("swagger-ui")));
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
    }

    @Test
    void describesEndpointsAndTheirLogin() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme")
                        .value("bearer"))
                .andExpect(jsonPath("$.security[0].bearerAuth").exists())
                .andExpect(jsonPath("$.paths['/api/v1/barcodes/lookup'].post").exists())
                .andExpect(
                        jsonPath("$.paths['/api/v1/medications'].get.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/medications'].get.parameters.length()")
                        .value(2))
                .andExpect(
                        jsonPath("$.paths['/api/auth/register'].post.security").value(empty()))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.security").value(empty()))
                .andExpect(jsonPath("$.paths['/api/auth/google'].post.security").value(empty()))
                .andExpect(jsonPath("$.paths['/api/v1/info'].get.security").value(empty()));
    }

    @Test
    void keepsApiProtected() throws Exception {
        mvc.perform(get("/api/v1/medications")).andExpect(status().isUnauthorized());
    }
}
