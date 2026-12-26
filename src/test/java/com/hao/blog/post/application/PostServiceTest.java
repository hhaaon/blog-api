package com.hao.blog.post.application;

import com.hao.blog.post.domain.Post;
import com.hao.blog.post.domain.PostRepository;
import com.hao.blog.user.domain.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static com.hao.blog.testsupport.TestPosts.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

    private static final Long AUTHOR_ID = 42L;
    private static final Long OWNER_ID = 17L;
    private static final Long OTHER_USER_ID = 99L;
    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");

    @Mock
    private PostRepository postRepository;

    @Mock
    private PostCacheService postCacheService;

    private PostService postService;

    @BeforeEach
    void setUp() {
        postService = new PostService(
                postRepository,
                postCacheService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void createPost_validInput_createsPostWithAuthenticatedAuthor() {
        // Arrange
        Post savedPost = published(
                1L,
                "Learning Spring",
                "My first post",
                AUTHOR_ID
        );

        when(postRepository.save(any(Post.class)))
                .thenReturn(savedPost);

        // Act
        Post result = postService.createPost(
                "Learning Spring",
                "My first post",
                true,
                AUTHOR_ID
        );

        // Assert
        ArgumentCaptor<Post> captor =
                ArgumentCaptor.forClass(Post.class);

        verify(postRepository)
                .save(captor.capture());

        Post postPassedToRepository = captor.getValue();

        assertNull(postPassedToRepository.id());

        assertEquals(
                "Learning Spring",
                postPassedToRepository.title()
        );

        assertEquals(
                "My first post",
                postPassedToRepository.content()
        );

        assertEquals(
                AUTHOR_ID,
                postPassedToRepository.authorId()
        );

        assertEquals(NOW, postPassedToRepository.publishedAt());

        assertEquals(1L, result.id());
        assertEquals("Learning Spring", result.title());
        assertEquals("My first post", result.content());
        assertEquals(AUTHOR_ID, result.authorId());

        /*
         * Creating a new post does not make an existing
         * single-post cache entry stale.
         */
        verifyNoInteractions(postCacheService);
    }

    @Test
    void getPost_existingId_returnsCachedPostView() {
        // Arrange
        PostView cachedView = new PostView(
                1L,
                "Learning Spring",
                "My first post",
                AUTHOR_ID,
                PUBLISHED_AT,
                UPDATED_AT,
                VERSION
        );

        when(postCacheService.getPost(1L))
                .thenReturn(cachedView);

        // Act
        PostView result = postService.getPost(1L);

        // Assert
        assertEquals(1L, result.id());
        assertEquals("Learning Spring", result.title());
        assertEquals("My first post", result.content());
        assertEquals(AUTHOR_ID, result.authorId());

        verify(postCacheService)
                .getPost(1L);

        /*
         * PostService itself no longer loads the repository
         * for the GET path.
         *
         * PostCacheService owns:
         *
         * cache hit -> Redis
         * cache miss -> repository -> PostView -> Redis
         */
        verifyNoInteractions(postRepository);
    }

    @Test
    void getPost_missingId_propagatesPostNotFoundException() {
        // Arrange
        when(postCacheService.getPost(999L))
                .thenThrow(new PostNotFoundException(999L));

        // Act + Assert
        assertThrows(
                PostNotFoundException.class,
                () -> postService.getPost(999L)
        );

        verify(postCacheService)
                .getPost(999L);

        verifyNoInteractions(postRepository);
    }

    @Test
    void updatePost_ownerUser_returnsUpdatedPostAndEvictsCache() {
        // Arrange
        Post existingPost = published(
                1L,
                "Original",
                "Original content",
                OWNER_ID
        );

        Post updatedPost = published(
                1L,
                "Changed",
                "New content",
                OWNER_ID
        );

        when(postRepository.findById(1L))
                .thenReturn(Optional.of(existingPost));

        when(postRepository.update(
                1L,
                "Changed",
                "New content",
                PUBLISHED_AT
        )).thenReturn(Optional.of(updatedPost));

        // Act
        Post result = postService.updatePost(
                1L,
                edit("Changed", "New content"),
                OWNER_ID,
                UserRole.USER
        );

        // Assert
        assertEquals(1L, result.id());
        assertEquals("Changed", result.title());
        assertEquals("New content", result.content());
        assertEquals(OWNER_ID, result.authorId());

        verify(postRepository)
                .findById(1L);

        verify(postRepository)
                .update(
                        1L,
                        "Changed",
                        "New content",
                        PUBLISHED_AT
                );

        /*
         * The authoritative DB write succeeded,
         * therefore the stale cached read model must
         * be invalidated.
         */
        verify(postCacheService)
                .evictPost(1L);
    }

    @Test
    void updatePost_missingPost_throwsPostNotFoundExceptionAndDoesNotEvictCache() {
        // Arrange
        when(postRepository.findById(999L))
                .thenReturn(Optional.empty());

        // Act + Assert
        assertThrows(
                PostNotFoundException.class,
                () -> postService.updatePost(
                        999L,
                        edit("Changed", "New content"),
                        AUTHOR_ID,
                        UserRole.USER
                )
        );

        verify(postRepository)
                .findById(999L);

        verify(postRepository, never())
                .update(
                        anyLong(),
                        anyString(),
                        anyString(),
                        any()
                );

        /*
         * Nothing changed in PostgreSQL,
         * therefore there is nothing stale to evict.
         */
        verify(postCacheService, never())
                .evictPost(anyLong());
    }

    @Test
    void updatePost_nonOwnerUser_throwsPostAccessDeniedExceptionAndDoesNotEvictCache() {
        // Arrange
        Post existingPost = published(
                1L,
                "Original",
                "Content",
                OWNER_ID
        );

        when(postRepository.findById(1L))
                .thenReturn(Optional.of(existingPost));

        // Act + Assert
        assertThrows(
                PostAccessDeniedException.class,
                () -> postService.updatePost(
                        1L,
                        edit("Changed", "New content"),
                        OTHER_USER_ID,
                        UserRole.USER
                )
        );

        verify(postRepository)
                .findById(1L);

        verify(postRepository, never())
                .update(
                        anyLong(),
                        anyString(),
                        anyString(),
                        any()
                );

        /*
         * Authorization failed before mutation,
         * so the existing cache remains valid.
         */
        verify(postCacheService, never())
                .evictPost(anyLong());
    }

    @Test
    void updatePost_nonOwnerAdmin_updatesPostAndEvictsCache() {
        // Arrange
        Post existingPost = published(
                1L,
                "Original title",
                "Original content",
                OWNER_ID
        );

        Post updatedPost = published(
                1L,
                "Admin changed title",
                "Admin changed content",
                OWNER_ID
        );

        when(postRepository.findById(1L))
                .thenReturn(Optional.of(existingPost));

        when(postRepository.update(
                1L,
                "Admin changed title",
                "Admin changed content",
                PUBLISHED_AT
        )).thenReturn(Optional.of(updatedPost));

        // Act
        Post result = postService.updatePost(
                1L,
                edit("Admin changed title", "Admin changed content"),
                OTHER_USER_ID,
                UserRole.ADMIN
        );

        // Assert
        assertEquals(
                "Admin changed title",
                result.title()
        );

        assertEquals(
                "Admin changed content",
                result.content()
        );

        /*
         * Admin authorization overrides the ownership
         * restriction, but does NOT transfer ownership.
         */
        assertEquals(
                OWNER_ID,
                result.authorId()
        );

        verify(postRepository)
                .findById(1L);

        verify(postRepository)
                .update(
                        1L,
                        "Admin changed title",
                        "Admin changed content",
                        PUBLISHED_AT
                );

        verify(postCacheService)
                .evictPost(1L);
    }

    @Test
    void updatePost_repositoryUpdateReturnsEmpty_throwsPostNotFoundExceptionAndDoesNotEvictCache() {
        // Arrange
        Post existingPost = published(
                1L,
                "Original",
                "Original content",
                OWNER_ID
        );

        when(postRepository.findById(1L))
                .thenReturn(Optional.of(existingPost));

        /*
         * Simulates the row disappearing between
         * authorization/load and the actual update.
         */
        when(postRepository.update(
                1L,
                "Changed",
                "New content",
                PUBLISHED_AT
        )).thenReturn(Optional.empty());

        // Act + Assert
        assertThrows(
                PostNotFoundException.class,
                () -> postService.updatePost(
                        1L,
                        edit("Changed", "New content"),
                        OWNER_ID,
                        UserRole.USER
                )
        );

        verify(postRepository)
                .findById(1L);

        verify(postRepository)
                .update(
                        1L,
                        "Changed",
                        "New content",
                        PUBLISHED_AT
                );

        /*
         * updatePost() did not successfully produce
         * the updated authoritative state, so eviction
         * must not be requested.
         */
        verify(postCacheService, never())
                .evictPost(anyLong());
    }

    @Test
    void createPost_draft_hasNoPublicationDate() {
        when(postRepository.save(any(Post.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Post result = postService.createPost(
                "Title",
                "Content",
                false,
                AUTHOR_ID
        );

        assertNull(result.publishedAt());
    }

    @Test
    void updatePost_publishingADraft_datesItNow() {
        givenPost(draft(1L, "Title", "Content", OWNER_ID));

        update(new PostChange("Title", "Content", true, null));

        verify(postRepository).update(1L, "Title", "Content", NOW);
        verify(postCacheService).evictPost(1L);
    }

    @Test
    void updatePost_unpublishing_removesTheDate() {
        givenPost(published(1L, "Title", "Content", OWNER_ID));

        update(new PostChange("Title", "Content", false, null));

        verify(postRepository).update(1L, "Title", "Content", null);
        verify(postCacheService).evictPost(1L);
    }

    @Test
    void updatePost_alreadyPublished_keepsTheFirstDate() {
        givenPost(published(1L, "Title", "Content", OWNER_ID));

        update(new PostChange("Changed", "Content", true, null));

        verify(postRepository).update(1L, "Changed", "Content", PUBLISHED_AT);
    }

    @Test
    void updatePost_draftWithoutPublishedFlag_staysADraft() {
        givenPost(draft(1L, "Title", "Content", OWNER_ID));

        update(new PostChange("Changed", "Content", null, null));

        verify(postRepository).update(1L, "Changed", "Content", null);
    }

    @Test
    void updatePost_startedFromAnOlderVersion_isRejected() {
        when(postRepository.findById(1L))
                .thenReturn(Optional.of(
                        published(1L, "Title", "Content", OWNER_ID)
                ));

        assertThrows(
                PostConflictException.class,
                () -> update(new PostChange(
                        "Changed",
                        "Content",
                        null,
                        VERSION - 1
                ))
        );

        verify(postRepository, never())
                .update(anyLong(), anyString(), anyString(), any());
        verifyNoInteractions(postCacheService);
    }

    @Test
    void updatePost_startedFromTheCurrentVersion_isSaved() {
        givenPost(published(1L, "Title", "Content", OWNER_ID));

        update(new PostChange("Changed", "Content", null, VERSION));

        verify(postRepository).update(1L, "Changed", "Content", PUBLISHED_AT);
    }

    @Test
    void deletePost_ownerAndAdmin_deletePostAndEvictCache() {
        when(postRepository.findById(1L))
                .thenReturn(Optional.of(
                        published(1L, "Title", "Content", OWNER_ID)
                ));

        postService.deletePost(1L, OWNER_ID, UserRole.USER);
        postService.deletePost(1L, OTHER_USER_ID, UserRole.ADMIN);

        verify(postRepository, times(2)).delete(1L);
        verify(postCacheService, times(2)).evictPost(1L);
    }

    @Test
    void deletePost_otherUser_isDenied() {
        when(postRepository.findById(1L))
                .thenReturn(Optional.of(
                        published(1L, "Title", "Content", OWNER_ID)
                ));

        assertThrows(
                PostAccessDeniedException.class,
                () -> postService.deletePost(1L, OTHER_USER_ID, UserRole.USER)
        );

        verify(postRepository, never()).delete(anyLong());
        verifyNoInteractions(postCacheService);
    }

    @Test
    void deletePost_missingPost_throwsPostNotFoundException() {
        when(postRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(
                PostNotFoundException.class,
                () -> postService.deletePost(999L, OWNER_ID, UserRole.ADMIN)
        );

        verify(postRepository, never()).delete(anyLong());
    }

    private static PostChange edit(String title, String content) {
        return new PostChange(title, content, null, null);
    }

    private void givenPost(Post post) {
        when(postRepository.findById(1L)).thenReturn(Optional.of(post));
        when(postRepository.update(anyLong(), anyString(), anyString(), any()))
                .thenReturn(Optional.of(post));
    }

    private void update(PostChange change) {
        postService.updatePost(1L, change, OWNER_ID, UserRole.USER);
    }
}
