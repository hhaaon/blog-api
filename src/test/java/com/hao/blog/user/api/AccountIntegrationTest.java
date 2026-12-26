package com.hao.blog.user.api;

import com.hao.blog.testsupport.PostgresTestConfiguration;
import com.hao.blog.user.application.RegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class AccountIntegrationTest {

    private static final String PASSWORD = "first password";
    private static final String NEW_PASSWORD = "second password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String email;

    @BeforeEach
    void register() {
        email = UUID.randomUUID() + "@example.com";
        registrationService.register(email, PASSWORD);
    }

    @Test
    void logout_endsTheSession() throws Exception {
        MockHttpSession session = login(PASSWORD);
        assertSignedIn(session);

        mockMvc.perform(post("/auth/logout").session(session).with(csrf()))
                .andExpect(status().isNoContent());

        assertSignedOut(session);
    }

    @Test
    void logout_withoutCsrfToken_isRejected() throws Exception {
        MockHttpSession session = login(PASSWORD);

        mockMvc.perform(post("/auth/logout").session(session))
                .andExpect(status().isForbidden());

        assertSignedIn(session);
    }

    @Test
    void newPassword_replacesTheOldOne_andSignsOutOtherSessions()
            throws Exception {

        MockHttpSession thisSession = login(PASSWORD);
        MockHttpSession otherSession = login(PASSWORD);

        changePassword(thisSession, PASSWORD, NEW_PASSWORD)
                .andExpect(status().isNoContent());

        assertSignedIn(thisSession);
        assertSignedOut(otherSession);

        tryLogin(PASSWORD).andExpect(status().isUnauthorized());
        login(NEW_PASSWORD);
    }

    @Test
    void wrongCurrentPassword_changesNothing() throws Exception {
        MockHttpSession session = login(PASSWORD);

        changePassword(session, "not the password", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));

        assertSignedIn(session);
        login(PASSWORD);
    }

    /** The last one has 30 letters, but takes 90 bytes. */
    @ParameterizedTest
    @CsvSource({
            "1234567, 1",
            "a, 73",
            "ậ, 30"
    })
    void passwordOfTheWrongLength_isRejected(String text, int times)
            throws Exception {

        String password = text.repeat(times);

        changePassword(login(PASSWORD), PASSWORD, password)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").isNotEmpty());

        mockMvc.perform(post("/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("new@example.com", password)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").isNotEmpty());
    }

    @Test
    void registration_withoutARealEmail_isRejected() throws Exception {
        mockMvc.perform(post("/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("not an email", PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email")
                        .value("must be an email address"));
    }

    @Test
    void changedRole_endsTheSession() throws Exception {
        MockHttpSession session = login(PASSWORD);

        jdbcTemplate.update(
                "UPDATE users SET role = 'ADMIN' WHERE email = ?",
                email
        );

        assertSignedOut(session);
    }

    private void assertSignedIn(MockHttpSession session) throws Exception {
        mockMvc.perform(get("/auth/me").session(session))
                .andExpect(status().isOk());
    }

    private void assertSignedOut(MockHttpSession session) throws Exception {
        mockMvc.perform(get("/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions changePassword(
            MockHttpSession session,
            String currentPassword,
            String newPassword
    ) throws Exception {

        return mockMvc.perform(put("/auth/password")
                .session(session)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"currentPassword": "%s", "newPassword": "%s"}
                        """.formatted(currentPassword, newPassword)));
    }

    private MockHttpSession login(String password) throws Exception {
        return (MockHttpSession) tryLogin(password)
                .andExpect(status().isNoContent())
                .andReturn()
                .getRequest()
                .getSession(false);
    }

    private ResultActions tryLogin(String password) throws Exception {
        return mockMvc.perform(post("/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email, password)));
    }

    private static String credentials(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }
}
