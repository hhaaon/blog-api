package com.hao.blog.project.application;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * What the author writes about a project. Only the name and the summary are
 * required; the others are empty when left out, never null.
 *
 * @param article    Markdown, shown on the project's own page
 * @param articleUrl a page to link to when there is no article here
 */
@Embeddable
public record ProjectDetails(
        String name,
        String status,
        String summary,
        String technologies,
        @Column(name = "code_url") String codeUrl,
        @Column(name = "image_url") String imageUrl,
        @Column(name = "image_description") String imageDescription,
        String article,
        @Column(name = "article_url") String articleUrl
) {
}
