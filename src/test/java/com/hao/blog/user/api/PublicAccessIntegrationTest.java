package com.hao.blog.user.api;

import com.hao.blog.testsupport.PostgresTestConfiguration;
import com.hao.blog.user.application.RegistrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The settings of a public server with a single author. */
@SpringBootTest(properties = {
        "app.auth.registration-enabled=false",
        "app.auth.max-attempts=3"
})
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class PublicAccessIntegrationTest {

    private static final String EMAIL = "author@example.com";
    private static final String PASSWORD = "right password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RegistrationService registrationService;

    /** Link checkers use HEAD, which must be answered like GET. */
    @ParameterizedTest
    @CsvSource({"/posts, 200", "/posts/1, 404", "/, 200", "/admin/posts, 401"})
    void headRequest_getsTheStatusOfAGetRequest(
            String path,
            int expectedStatus
    ) throws Exception {
        mockMvc.perform(head(path)).andExpect(status().is(expectedStatus));
        mockMvc.perform(get(path)).andExpect(status().is(expectedStatus));
    }

    @Test
    void closedRegistration_isForbidden() throws Exception {
        send("/auth/register", "visitor@example.com", PASSWORD, "198.51.100.1")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REGISTRATION_CLOSED"));
    }

    @Test
    void passwordGuessing_blocksTheGuesserButNotTheAuthor() throws Exception {
        registrationService.register(EMAIL, PASSWORD);

        for (int i = 0; i < 3; i++) {
            send("/auth/login", EMAIL, "guess " + i, "203.0.113.7")
                    .andExpect(status().isUnauthorized());
        }

        send("/auth/login", EMAIL, PASSWORD, "203.0.113.7")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));

        send("/auth/login", EMAIL, PASSWORD, "198.51.100.4")
                .andExpect(status().isNoContent());
    }

    private ResultActions send(
            String path,
            String email,
            String password,
            String address
    ) throws Exception {

        return mockMvc.perform(post(path)
                .with(csrf())
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}
                        """.formatted(email, password)));
    }
}
