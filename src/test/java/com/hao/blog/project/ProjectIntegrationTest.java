package com.hao.blog.project;

import com.hao.blog.testsupport.PostgresTestConfiguration;
import com.hao.blog.user.domain.UserRole;
import com.hao.blog.user.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Follows projects through the real API and database. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class ProjectIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private AuthenticatedUser admin;
    private AuthenticatedUser reader;

    @BeforeEach
    void startWithTwoAccountsAndNoProjects() {
        jdbcTemplate.update("DELETE FROM projects");
        admin = insertUser(UserRole.ADMIN);
        reader = insertUser(UserRole.USER);
    }

    @Test
    void draft_isHiddenUntilPublished_andAgainAfterUnpublishing()
            throws Exception {

        int id = create("""
                {"name": "App", "summary": "Rough", "published": false}
                """).get("id").asInt();

        assertPublicNames();
        mockMvc.perform(get("/admin/projects").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("App"))
                .andExpect(jsonPath("$.items[0].publishedAt").isEmpty());

        update(id, """
                {"name": "App", "summary": "Finished", "article": "# Why",
                 "codeUrl": "https://github.com/me/app", "published": true}
                """);

        mockMvc.perform(get("/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].summary").value("Finished"))
                .andExpect(jsonPath("$.items[0].article").value("# Why"))
                .andExpect(jsonPath("$.items[0].codeUrl")
                        .value("https://github.com/me/app"))
                .andExpect(jsonPath("$.items[0].status").value(""))
                .andExpect(jsonPath("$.items[0].publishedAt").isNotEmpty());

        update(id, """
                {"name": "App", "summary": "Finished", "published": false}
                """);

        assertPublicNames();
    }

    @Test
    void newProjectsGoLast_andTheAuthorCanReorderThem() throws Exception {
        JsonNode first = createNamed("First");
        int second = createNamed("Second").get("id").asInt();
        int third = createNamed("Third").get("id").asInt();
        int firstId = first.get("id").asInt();

        assertPublicNames("First", "Second", "Third");

        mockMvc.perform(order(third, firstId, second))
                .andExpect(status().isNoContent());

        assertPublicNames("Third", "First", "Second");

        // Moving is not an edit: the text can still be saved.
        update(firstId, """
                {"name": "First again", "summary": "Text", "version": %d}
                """.formatted(first.get("version").asLong()));

        assertPublicNames("Third", "First again", "Second");
    }

    @Test
    void orderOfAnOutdatedList_isRejected() throws Exception {
        int first = createNamed("First").get("id").asInt();
        int second = createNamed("Second").get("id").asInt();

        for (int[] ids : new int[][]{
                {second}, {second, second}, {second, first, first + 1000}}) {

            mockMvc.perform(order(ids))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PROJECT_CONFLICT"));
        }

        assertPublicNames("First", "Second");
    }

    @Test
    void updateFromAnOlderVersion_isRejectedAndKeepsTheNewerText()
            throws Exception {

        JsonNode created = createNamed("App");
        int id = created.get("id").asInt();
        long version = created.get("version").asLong();
        String change = """
                {"name": "%s", "summary": "Text", "version": %d}
                """;

        update(id, change.formatted("From the laptop", version));

        mockMvc.perform(json(
                        put("/projects/{id}", id),
                        change.formatted("From the phone", version)
                ))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROJECT_CONFLICT"));

        assertPublicNames("From the laptop");
    }

    @Test
    void deletedProject_isGone() throws Exception {
        int id = createNamed("App").get("id").asInt();

        mockMvc.perform(json(delete("/projects/{id}", id), ""))
                .andExpect(status().isNoContent());

        assertPublicNames();
        mockMvc.perform(json(delete("/projects/{id}", id), ""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PROJECT_NOT_FOUND"));
    }

    @Test
    void onlyAdminsMayChangeProjectsOrSeeDrafts() throws Exception {
        int id = createNamed("App").get("id").asInt();
        String body = """
                {"name": "Changed", "summary": "Text", "ids": []}
                """;

        mockMvc.perform(get("/admin/projects"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/projects").with(user(reader)))
                .andExpect(status().isForbidden());

        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{
                post("/projects"),
                put("/projects/{id}", id),
                delete("/projects/{id}", id),
                put("/admin/projects/order")}) {

            mockMvc.perform(request
                            .with(user(reader))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/projects")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        assertPublicNames("App");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "javascript:alert(1)", "github.com/me/app", "https://a b"
    })
    void linkThatIsNotAWebAddress_isRejected(String link) throws Exception {
        for (String field : new String[]{"codeUrl", "imageUrl", "articleUrl"}) {
            mockMvc.perform(json(post("/projects"), """
                            {"name": "App", "summary": "Text", "%s": "%s"}
                            """.formatted(field, link)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors." + field).exists());
        }
    }

    @Test
    void nameAndSummary_areRequired() throws Exception {
        mockMvc.perform(json(post("/projects"), """
                        {"name": " ", "article": "Text"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.summary").exists());
    }

    @Test
    void website_mayReadProjects() throws Exception {
        mockMvc.perform(get("/projects")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "http://localhost:5500"
                ));
    }

    private void assertPublicNames(String... names) throws Exception {
        mockMvc.perform(get("/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name", is(List.of(names))));
    }

    private JsonNode createNamed(String name) throws Exception {
        return create("""
                {"name": "%s", "summary": "Text"}
                """.formatted(name));
    }

    private JsonNode create(String body) throws Exception {
        return objectMapper.readTree(
                mockMvc.perform(json(post("/projects"), body))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString()
        );
    }

    private void update(int id, String body) throws Exception {
        mockMvc.perform(json(put("/projects/{id}", id), body))
                .andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder order(int... ids) {
        return json(
                put("/admin/projects/order"),
                objectMapper.writeValueAsString(Map.of("ids", ids))
        );
    }

    private MockHttpServletRequestBuilder json(
            MockHttpServletRequestBuilder request,
            String body
    ) {
        return request
                .with(user(admin))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private AuthenticatedUser insertUser(UserRole role) {
        String email = UUID.randomUUID() + "@example.com";

        Long id = jdbcTemplate.queryForObject(
                """
                INSERT INTO users (email, password_hash, role)
                VALUES (?, 'unused', ?)
                RETURNING id
                """,
                Long.class,
                email,
                role.name()
        );

        return new AuthenticatedUser(id, email, "unused", role);
    }
}
