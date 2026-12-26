package com.hao.blog.post.domain;

import java.time.Instant;

/**
 * @param publishedAt null for a draft
 * @param version     goes up with every change
 */
public record Post(
        Long id,
        String title,
        String content,
        Long authorId,
        Instant publishedAt,
        Instant updatedAt,
        Long version
) {

    public Post {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title is required");
        }

        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("content is required");
        }
    }

    /** A post that is not saved yet. */
    public Post(
            String title,
            String content,
            Long authorId,
            Instant publishedAt
    ) {
        this(null, title, content, authorId, publishedAt, null, null);
    }

    public boolean isPublished() {
        return publishedAt != null;
    }
}
