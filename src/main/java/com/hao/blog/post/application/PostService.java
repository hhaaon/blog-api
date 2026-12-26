package com.hao.blog.post.application;

import com.hao.blog.post.domain.PageResult;
import com.hao.blog.post.domain.Post;
import com.hao.blog.post.domain.PostRepository;
import com.hao.blog.user.domain.UserRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final PostCacheService postCacheService;
    private final Clock clock;

    public PostService(
            PostRepository postRepository,
            PostCacheService postCacheService,
            Clock clock
    ) {
        this.postRepository = postRepository;
        this.postCacheService = postCacheService;
        this.clock = clock;
    }

    @Transactional
    public Post createPost(
            String title,
            String content,
            boolean published,
            Long authorId
    ) {
        Post post = new Post(
                title,
                content,
                authorId,
                published ? now() : null
        );

        return postRepository.save(post);
    }

    // No transaction here: a post found in the cache needs no database connection.
    public PostView getPost(Long id) {
        return postCacheService.getPost(id);
    }

    public PageResult<Post> findPublished(int page, int size) {
        return postRepository.findPublished(page, size);
    }

    public PageResult<Post> findAll(int page, int size) {
        return postRepository.findAll(page, size);
    }

    @Transactional
    public Post updatePost(
            Long id,
            PostChange change,
            Long callerId,
            UserRole callerRole
    ) {
        Post existing = findChangeable(id, callerId, callerRole);

        if (change.version() != null
                && !change.version().equals(existing.version())) {
            throw new PostConflictException();
        }

        Post updated = postRepository.update(
                id,
                change.title(),
                change.content(),
                publishedAt(existing, change.published())
        ).orElseThrow(() -> new PostNotFoundException(id));

        evictAfterCommit(id);

        return updated;
    }

    @Transactional
    public void deletePost(Long id, Long callerId, UserRole callerRole) {
        findChangeable(id, callerId, callerRole);

        postRepository.delete(id);

        evictAfterCommit(id);
    }

    private Post findChangeable(Long id, Long callerId, UserRole callerRole) {
        Post existing = postRepository.findById(id)
                .orElseThrow(() -> new PostNotFoundException(id));

        if (!existing.authorId().equals(callerId) && callerRole != UserRole.ADMIN) {
            throw new PostAccessDeniedException();
        }

        return existing;
    }

    /** Editing a published post keeps the date it was first published. */
    private Instant publishedAt(Post existing, Boolean published) {
        if (published == null || published == existing.isPublished()) {
            return existing.publishedAt();
        }

        return published ? now() : null;
    }

    /** As precise as PostgreSQL, so a saved time reads back the same. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Evicting earlier would let a reader put the old post back into the cache
     * before the change is committed.
     */
    private void evictAfterCommit(Long id) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            postCacheService.evictPost(id);
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        postCacheService.evictPost(id);
                    }
                }
        );
    }
}
