package com.hao.blog.post.api;

import com.hao.blog.post.application.PostView;
import com.hao.blog.post.domain.Post;

import java.time.Instant;

/**
 * @param publishedAt null for a draft
 * @param version     send it back when updating, so that a newer change is not
 *                    overwritten
 */
public record PostResponse(
        Long id,
        String title,
        String content,
        Instant publishedAt,
        Instant updatedAt,
        Long version
) {

    static PostResponse from(Post post) {
        return new PostResponse(
                post.id(),
                post.title(),
                post.content(),
                post.publishedAt(),
                post.updatedAt(),
                post.version()
        );
    }

    static PostResponse from(PostView post) {
        return new PostResponse(
                post.id(),
                post.title(),
                post.content(),
                post.publishedAt(),
                post.updatedAt(),
                post.version()
        );
    }
}
