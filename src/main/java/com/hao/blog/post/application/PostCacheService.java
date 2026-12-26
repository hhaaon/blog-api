package com.hao.blog.post.application;

import com.hao.blog.post.domain.Post;
import com.hao.blog.post.domain.PostRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

@Component
public class PostCacheService {

    private final PostRepository postRepository;

    public PostCacheService(PostRepository postRepository) {
        this.postRepository = postRepository;
    }

    /** Drafts count as not found, so they are never cached or shown. */
    @Cacheable(cacheNames = "posts", key = "#id")
    public PostView getPost(Long id) {
        return postRepository.findById(id)
                .filter(Post::isPublished)
                .map(this::toView)
                .orElseThrow(() -> new PostNotFoundException(id));
    }

    @CacheEvict(cacheNames = "posts", key = "#id")
    public void evictPost(Long id) {
    }

    private PostView toView(Post post) {
        return new PostView(
                post.id(),
                post.title(),
                post.content(),
                post.authorId(),
                post.publishedAt(),
                post.updatedAt(),
                post.version()
        );
    }
}
