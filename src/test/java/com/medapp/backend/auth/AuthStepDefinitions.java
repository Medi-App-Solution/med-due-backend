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
import org.springframework.boot.test.web.server.LocalServerPort;

public class AuthStepDefinitions {

    private final HttpClient httpClient = HttpClient.newHttpClient();

    private final UserRepository userRepository;
    private final int port;

    private String email;
    private String password;
    private HttpResponse<String> response;

    public AuthStepDefinitions(UserRepository userRepository, @LocalServerPort int port) {
        this.userRepository = userRepository;
        this.port = port;
    }

    @Before
    public void resetDatabase() {
        userRepository.deleteAll();
        response = null;
    }

    @Given("I use the credentials {string} and {string}")
    public void useCredentials(String email, String password) {
        this.email = email;
        this.password = password;
    }

    @Given("a user with the credentials {string} and {string} is registered")
    public void registeredUser(String email, String password) throws Exception {
        useCredentials(email, password);
        post("/api/auth/register");
        assertThat(response.statusCode()).isEqualTo(201);
    }

    @When("I register")
    public void register() throws Exception {
        post("/api/auth/register");
    }

    @When("I log in")
    public void login() throws Exception {
        post("/api/auth/login");
    }

    @Then("I receive HTTP status {int} and an access token")
    public void receiveStatusAndAccessToken(int expectedStatus) {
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
