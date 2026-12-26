package com.hao.blog.post.infrastructure;

import com.hao.blog.post.domain.PageResult;
import com.hao.blog.post.domain.Post;
import com.hao.blog.post.domain.PostRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class InMemoryPostRepository implements PostRepository {

    private final Map<Long, Post> posts = new HashMap<>();
    private long idCounter = 1L;

    @Override
    public Post save(Post post) {
        Long id = idCounter++;

        Post savedPost = new Post(
                id,
                post.title(),
                post.content(),
                post.authorId(),
                post.publishedAt(),
                null,
                null
        );

        posts.put(
                id,
                savedPost
        );

        return savedPost;
    }

    @Override
    public Optional<Post> findById(Long id) {
        return Optional.ofNullable(posts.get(id));
    }

    @Override
    public PageResult<Post> findPublished(int page, int size) {
        return null;
    }

    @Override
    public PageResult<Post> findAll(int page, int size) {
        return null;
    }

    @Override
    public Optional<Post> update(
            Long id,
            String title,
            String content,
            Instant publishedAt
    ) {
        return Optional.empty();
    }

    @Override
    public void delete(Long id) {
        posts.remove(id);
    }
}
