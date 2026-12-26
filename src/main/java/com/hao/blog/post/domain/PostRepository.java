package com.hao.blog.post.domain;

import java.time.Instant;
import java.util.Optional;

public interface PostRepository {

    Post save(Post post);

    Optional<Post> findById(Long id);

    /** Published posts, newest first. */
    PageResult<Post> findPublished(int page, int size);

    /** Drafts and published posts, last changed first. */
    PageResult<Post> findAll(int page, int size);

    Optional<Post> update(
            Long id,
            String title,
            String content,
            Instant publishedAt
    );

    void delete(Long id);
}
