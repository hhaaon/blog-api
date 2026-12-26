package com.hao.blog.post.application;

/**
 * @param published true to publish, false to turn back into a draft, null to
 *                  leave as it is
 * @param version   the version the writer started from, so that a newer change
 *                  is not overwritten; null to skip that check
 */
public record PostChange(
        String title,
        String content,
        Boolean published,
        Long version
) {
}
