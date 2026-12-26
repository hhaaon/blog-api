package com.hao.blog.common.exception;

import com.hao.blog.testsupport.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;

import static org.assertj.core.api.Assertions.assertThat;

/*
 * Uses a real server. After an error, the servlet container sends the request
 * through the security filters a second time, and MockMvc skips that step.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestConfiguration.class)
class ErrorResponseIntegrationTest {

    private final HttpClient client = HttpClient.newBuilder()
            .cookieHandler(new CookieManager())
            .build();

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void pageSizeTooLarge_isABadRequestThatNamesTheParameter()
            throws Exception {

        HttpResponse<String> response = get("/posts?size=101");

        assertThat(response.statusCode()).isEqualTo(400);

        JsonNode body = objectMapper.readTree(response.body());
        assertThat(body.get("code").asString())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(body.get("errors").get("size").asString())
                .isEqualTo("must be less than or equal to 100");
    }

    @Test
    void postIdThatIsNotANumber_isABadRequest() throws Exception {
        assertError(get("/posts/abc"), 400, "BAD_REQUEST");
    }

    @Test
    void suspiciousPath_isABadRequest() throws Exception {
        assertThat(get("/posts//1").statusCode()).isEqualTo(400);
    }

    @Test
    void malformedJson_isABadRequest() throws Exception {
        assertError(
                postWithCsrf("/auth/login", "{\"email\":"),
                400,
                "BAD_REQUEST"
        );
    }

    @Test
    void protectedEndpoint_asksTheVisitorToSignIn() throws Exception {
        assertError(get("/auth/me"), 401, "NOT_SIGNED_IN");
    }

    @Test
    void missingCsrfToken_isForbidden() throws Exception {
        HttpResponse<String> response = client.send(
                request("/auth/login")
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{}"))
                        .build(),
                BodyHandlers.ofString()
        );

        assertError(response, 403, "INVALID_CSRF_TOKEN");
    }

    private void assertError(
            HttpResponse<String> response,
            int status,
            String code
    ) {
        assertThat(response.statusCode()).isEqualTo(status);

        JsonNode body = objectMapper.readTree(response.body());
        assertThat(body.get("code").asString()).isEqualTo(code);
        assertThat(body.get("message").asString()).isNotBlank();
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(request(path).build(), BodyHandlers.ofString());
    }

    private HttpResponse<String> postWithCsrf(String path, String json)
            throws Exception {

        JsonNode csrf = objectMapper.readTree(get("/auth/csrf").body());

        return client.send(
                request(path)
                        .header("Content-Type", "application/json")
                        .header(
                                csrf.get("headerName").asString(),
                                csrf.get("token").asString()
                        )
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build(),
                BodyHandlers.ofString()
        );
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + path)
        );
    }
}
