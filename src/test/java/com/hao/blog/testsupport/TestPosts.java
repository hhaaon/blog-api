package com.hao.blog.testsupport;

import com.hao.blog.post.domain.Post;

import java.time.Instant;

/** Posts as the database would return them. */
public final class TestPosts {

    public static final Instant PUBLISHED_AT =
            Instant.parse("2026-01-02T03:04:05Z");

    public static final Instant UPDATED_AT =
            Instant.parse("2026-02-03T04:05:06Z");

    public static final Long VERSION = 3L;

    private TestPosts() {
    }

    public static Post published(
            Long id,
            String title,
            String content,
            Long authorId
    ) {
        return new Post(
                id,
                title,
                content,
                authorId,
                PUBLISHED_AT,
                UPDATED_AT,
                VERSION
        );
    }

    public static Post draft(
            Long id,
            String title,
            String content,
            Long authorId
    ) {
        return new Post(
                id,
                title,
                content,
                authorId,
                null,
                UPDATED_AT,
                VERSION
        );
    }
}
