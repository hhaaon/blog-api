package com.hao.blog.post.api;

import jakarta.validation.constraints.NotBlank;

/**
 * @param published false saves a draft; left out, the post is published
 */
public record CreatePostRequest(
        @NotBlank String title,
        @NotBlank String content,
        Boolean published
) {
}
