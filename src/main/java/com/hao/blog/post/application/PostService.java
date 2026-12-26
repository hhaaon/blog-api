package com.hao.blog.post.application;

import com.hao.blog.post.domain.PageResult;
import com.hao.blog.post.domain.Post;
import com.hao.blog.post.domain.PostRepository;
import com.hao.blog.user.domain.UserRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final PostCacheService postCacheService;

    public PostService(
            PostRepository postRepository,
            PostCacheService postCacheService
    ) {
        this.postRepository = postRepository;
        this.postCacheService = postCacheService;
    }

    @Transactional
    public Post createPost(String title, String content, Long authorId) {
        Post post = new Post(
                null,
                title,
                content,
                authorId
        );

        return postRepository.save(post);
    }

    // No transaction here: a post found in the cache needs no database connection.
    public PostView getPost(Long id) {
        return postCacheService.getPost(id);
    }

    public PageResult<Post> findAll(int page, int size) {
        return postRepository.findAll(page, size);
    }

    @Transactional
    public Post updatePost(
            Long id,
            String title,
            String content,
            Long callerId,
            UserRole callerRole
    ) {
        Post existing = postRepository.findById(id)
                .orElseThrow(() -> new PostNotFoundException(id));

        if (!existing.authorId().equals(callerId) && callerRole != UserRole.ADMIN) {
            throw new PostAccessDeniedException();
        }

        Post updated = postRepository.update(id, title, content)
                .orElseThrow(() -> new PostNotFoundException(id));

        evictAfterCommit(id);

        return updated;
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
