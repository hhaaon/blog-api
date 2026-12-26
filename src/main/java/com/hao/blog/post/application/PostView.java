package com.hao.blog.post.application;

import java.time.Instant;

public record PostView(
        Long id,
        String title,
        String content,
        Long authorId,
        Instant publishedAt,
        Instant updatedAt,
        Long version
) {}
