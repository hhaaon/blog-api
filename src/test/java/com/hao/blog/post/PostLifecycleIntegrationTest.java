package com.hao.blog.post;

import com.hao.blog.testsupport.PostgresTestConfiguration;
import com.hao.blog.testsupport.RedisTestConfiguration;
import com.hao.blog.user.domain.UserRole;
import com.hao.blog.user.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Follows posts through the real API, database and cache. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({
        PostgresTestConfiguration.class,
        RedisTestConfiguration.class
})
class PostLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private AuthenticatedUser admin;
    private AuthenticatedUser reader;

    @BeforeEach
    void createUsers() {
        admin = insertUser(UserRole.ADMIN);
        reader = insertUser(UserRole.USER);
    }

    @Test
    void draft_isHiddenUntilPublished_andAgainAfterUnpublishing()
            throws Exception {

        JsonNode draft = create("""
                {"title": "Idea", "content": "Rough", "published": false}
                """);
        int id = draft.get("id").asInt();

        assertHiddenFromReaders(id);
        mockMvc.perform(get("/admin/posts").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id))
                .andExpect(jsonPath("$.items[0].publishedAt").isEmpty());

        update(id, """
                {"title": "Idea", "content": "Finished", "published": true}
                """);

        mockMvc.perform(get("/posts/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Finished"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());
        mockMvc.perform(get("/posts"))
                .andExpect(jsonPath("$.items[*].id", hasItem(id)));

        // The read above filled the cache, so this also proves the eviction.
        update(id, """
                {"title": "Idea", "content": "Finished", "published": false}
                """);

        assertHiddenFromReaders(id);
    }

    @Test
    void deletedPost_isGoneForEveryone() throws Exception {
        int id = create("""
                {"title": "Title", "content": "Content"}
                """).get("id").asInt();

        // Fills the cache.
        mockMvc.perform(get("/posts/{id}", id)).andExpect(status().isOk());

        mockMvc.perform(delete("/posts/{id}", id)
                        .with(user(admin))
                        .with(csrf()))
                .andExpect(status().isNoContent());

        assertHiddenFromReaders(id);
        mockMvc.perform(delete("/posts/{id}", id)
                        .with(user(admin))
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateFromAnOlderVersion_isRejectedAndKeepsTheNewerText()
            throws Exception {

        JsonNode created = create("""
                {"title": "Title", "content": "Content"}
                """);
        int id = created.get("id").asInt();
        long version = created.get("version").asLong();

        String change = """
                {"title": "%s", "content": "Content", "version": %d}
                """;

        update(id, change.formatted("From the laptop", version));

        mockMvc.perform(json(
                        put("/posts/{id}", id),
                        change.formatted("From the phone", version)
                ))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("POST_CONFLICT"));

        mockMvc.perform(get("/posts/{id}", id))
                .andExpect(jsonPath("$.title").value("From the laptop"));
    }

    @Test
    void onlyAdminsSeeDrafts_andOnlySignedInUsersDelete() throws Exception {
        mockMvc.perform(get("/admin/posts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/posts").with(user(reader)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        int id = create("""
                {"title": "Title", "content": "Content"}
                """).get("id").asInt();

        mockMvc.perform(delete("/posts/{id}", id).with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/posts/{id}", id)
                        .with(user(reader))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/posts/{id}", id)).andExpect(status().isOk());
    }

    private void assertHiddenFromReaders(int id) throws Exception {
        mockMvc.perform(get("/posts/{id}", id))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/posts"))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(id))));
    }

    private JsonNode create(String body) throws Exception {
        return objectMapper.readTree(
                mockMvc.perform(json(post("/posts"), body))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString()
        );
    }

    private void update(int id, String body) throws Exception {
        mockMvc.perform(json(put("/posts/{id}", id), body))
                .andExpect(status().isOk());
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
