package com.hao.blog.post.api;

import jakarta.validation.constraints.NotBlank;

/**
 * @param published true to publish, false to turn back into a draft; left out,
 *                  this does not change
 * @param version   the version the writer started from; left out, a newer
 *                  change is overwritten
 */
public record UpdatePostRequest(
        @NotBlank String title,
        @NotBlank String content,
        Boolean published,
        Long version
) {
}
