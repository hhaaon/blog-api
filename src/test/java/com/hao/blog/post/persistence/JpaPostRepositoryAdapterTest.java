package com.hao.blog.post.persistence;

import com.hao.blog.post.domain.PageResult;
import com.hao.blog.post.domain.Post;
import com.hao.blog.post.domain.PostRepository;
import com.hao.blog.testsupport.PostgresTestConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@Import({
        PostgresTestConfiguration.class,
        JpaPostRepositoryAdapter.class
})
class JpaPostRepositoryAdapterTest {

    @Autowired
    private PostRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private static final Instant NOW =
            Instant.parse("2026-01-02T03:04:05.123456Z");

    private Long authorId;

    @BeforeEach
    void setUp() {
        authorId = createTestUserAndReturnId();
    }

    private Long createTestUserAndReturnId() {
        return jdbcTemplate.queryForObject(
                """
                INSERT INTO users (email, password_hash, role)
                VALUES (?, ?, ?)
                RETURNING id
                """,
                Long.class,
                "owner-" + UUID.randomUUID() + "@example.com",
                "unused-test-hash",
                "USER"
        );
    }

    @Test
    void save_persistsPostAndReturnsGeneratedId() {
        //Arrange
        Post post = new Post(
                "Learning JPA",
                "Testing persistence with PostgreSQL",
                authorId,
                NOW
        );

        //Act
        Post savedPost = repository.save(post);

        //Assert
        assertThat(savedPost.id()).isNotNull();
        assertThat(savedPost.title()).isEqualTo("Learning JPA");
        assertThat(savedPost.content())
                .isEqualTo("Testing persistence with PostgreSQL");
    }

    @Test
    void findById_returnsPersistedPostAfterPersistenceIsCleared() {
        //Arrange
        Post post = new Post(
                "Finding a persisted post",
                "Testing the real database read path",
                authorId,
                NOW
        );

        Post savedPost = repository.save(post);
        Long id = savedPost.id();

        entityManager.flush();
        entityManager.clear();

        Post foundPost = repository.findById(id)
                .orElseThrow();

        assertThat(foundPost.id()).isEqualTo(id);
        assertThat(foundPost.title())
                .isEqualTo("Finding a persisted post");
        assertThat(foundPost.content())
                .isEqualTo("Testing the real database read path");
    }

    @Test
    void findById_returnsEmptyWhenPostDoesNotExist() {
        //Arrange
        Optional<Post> result = repository.findById(999_999L);

        //Act + Assert
        assertThat(result).isEmpty();
    }

    @Test
    void findPublished_returnsRequestedPageWithNewestPostsFirst() {
        // Arrange
        Post post1 = repository.save(
                new Post("Post 1", "Content 1", authorId, NOW)
        );
        Post post2 = repository.save(
                new Post("Post 2", "Content 2", authorId, NOW)
        );
        Post post3 = repository.save(
                new Post("Post 3", "Content 3", authorId, NOW)
        );
        Post post4 = repository.save(
                new Post("Post 4", "Content 4", authorId, NOW)
        );
        Post post5 = repository.save(
                new Post("Post 5", "Content 5", authorId, NOW)
        );

        entityManager.flush();
        entityManager.clear();

        // Act
        PageResult<Post> result =
                repository.findPublished(0, 2);

        // Assert
        assertThat(result.items()).hasSize(2);
        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(2);
        assertThat(result.totalElements()).isEqualTo(5);
        assertThat(result.totalPages()).isEqualTo(3);

        assertThat(result.items())
                .extracting(Post::id)
                .containsExactly(
                        post5.id(),
                        post4.id()
                );
    }

    @Test
    void findPublished_leavesOutDraftsAndSortsByPublicationDate() {
        Post older = save("Older", NOW.minusSeconds(60));
        save("Draft", null);
        Post newer = save("Newer", NOW);
        Post oldest = save("Oldest", NOW.minusSeconds(120));

        PageResult<Post> result = repository.findPublished(0, 10);

        assertThat(result.items())
                .extracting(Post::id)
                .containsExactly(newer.id(), older.id(), oldest.id());
        assertThat(result.totalElements()).isEqualTo(3);
    }

    @Test
    void findAll_includesDraftsAndSortsByLastChange() {
        Post first = save("First", NOW);
        Post draft = save("Draft", null);

        repository.update(first.id(), "First, edited", "Content", NOW);

        assertThat(repository.findAll(0, 10).items())
                .extracting(Post::title)
                .containsExactly("First, edited", "Draft");
        assertThat(draft.isPublished()).isFalse();
    }

    @Test
    void update_returnsWhatTheDatabaseNowHolds() {
        Post saved = save("Before", null);

        Post updated = repository.update(saved.id(), "After", "Content", NOW)
                .orElseThrow();

        entityManager.clear();

        assertThat(updated).isEqualTo(
                repository.findById(saved.id()).orElseThrow()
        );
        assertThat(updated.version()).isEqualTo(saved.version() + 1);
        assertThat(updated.updatedAt()).isAfter(saved.updatedAt());
        assertThat(updated.publishedAt()).isEqualTo(NOW);
    }

    @Test
    void update_withoutADifference_changesNeitherVersionNorTime() {
        Post saved = save("Same", NOW);

        Post updated = repository.update(saved.id(), "Same", "Content", NOW)
                .orElseThrow();

        assertThat(updated).isEqualTo(saved);
    }

    @Test
    void delete_removesThePostAndItsComments() {
        Post saved = save("Title", NOW);

        jdbcTemplate.update(
                "INSERT INTO comments (content, post_id) VALUES ('Hi', ?)",
                saved.id()
        );

        repository.delete(saved.id());
        entityManager.flush();

        assertThat(repository.findById(saved.id())).isEmpty();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM comments WHERE post_id = ?",
                Long.class,
                saved.id()
        )).isZero();
    }

    private Post save(String title, Instant publishedAt) {
        Post saved = repository.save(
                new Post(title, "Content", authorId, publishedAt)
        );

        entityManager.flush();
        entityManager.clear();

        return saved;
    }
}
