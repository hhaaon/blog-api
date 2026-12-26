package com.hao.blog.post.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Upgrades a database that already holds published posts. */
class PostDatesMigrationTest {

    @Test
    void existingPosts_keepTheirTextAndStayPublishedInTheSameOrder() {
        try (PostgreSQLContainer postgres =
                     new PostgreSQLContainer("postgres:18")) {

            postgres.start();
            upgradeAndCheck(postgres);
        }
    }

    private void upgradeAndCheck(PostgreSQLContainer postgres) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(),
                postgres.getUsername(),
                postgres.getPassword()
        );
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Flyway.configure()
                .dataSource(dataSource)
                .target("5")
                .load()
                .migrate();

        jdbc.update("""
                INSERT INTO users (email, password_hash, role)
                VALUES ('writer@example.com', 'unused', 'ADMIN')
                """);
        jdbc.update("""
                INSERT INTO posts (title, content, author_id, version)
                SELECT title, 'Content', users.id, 4
                FROM users, (VALUES ('First'), ('Second')) AS old (title)
                """);

        Flyway.configure()
                .dataSource(dataSource)
                .load()
                .migrate();

        List<String> published = jdbc.queryForList("""
                SELECT title || ', ' || content || ', version ' || version
                FROM posts
                WHERE published_at IS NOT NULL AND updated_at IS NOT NULL
                ORDER BY published_at DESC, id DESC
                """, String.class);

        assertThat(published).containsExactly(
                "Second, Content, version 4",
                "First, Content, version 4"
        );
    }
}
