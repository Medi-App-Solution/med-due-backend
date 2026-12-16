package com.medapp.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

class AuthStepDefinitions {

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Autowired
    private UserRepository userRepository;

    @LocalServerPort
    private int port;

    private String email;
    private String password;
    private HttpResponse<String> response;

    @Before
    void resetDatabase() {
        userRepository.deleteAll();
        response = null;
    }

    @Given("ich verwende die Zugangsdaten {string} und {string}")
    void useCredentials(String email, String password) {
        this.email = email;
        this.password = password;
    }

    @Given("ein Benutzer mit den Zugangsdaten {string} und {string} registriert ist")
    void registeredUser(String email, String password) throws Exception {
        useCredentials(email, password);
        post("/api/auth/register");
        assertThat(response.statusCode()).isEqualTo(201);
    }

    @When("ich mich registriere")
    void register() throws Exception {
        post("/api/auth/register");
    }

    @When("ich mich anmelde")
    void login() throws Exception {
        post("/api/auth/login");
    }

    @Then("ich erhalte HTTP-Status {int} und einen Zugriffstoken")
    void receiveStatusAndAccessToken(int expectedStatus) {
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        String accessToken = JsonPath.read(response.body(), "$.accessToken");
        assertThat(accessToken).isNotBlank();
    }

    private void post(String path) throws Exception {
        String body = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
