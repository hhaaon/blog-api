package com.hao.blog.project.api;

import com.hao.blog.project.application.ProjectDetails;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * For creating and updating. See ProjectDetails for the texts.
 *
 * @param published false saves a draft; left out, a new project is published
 *                  and an existing one stays as it is
 * @param version   only for updating: the version the author started from; left
 *                  out, a newer change is overwritten
 */
public record ProjectRequest(
        @NotBlank String name,
        String status,
        @NotBlank String summary,
        String technologies,
        @Pattern(regexp = LINK, message = LINK_MESSAGE) String codeUrl,
        @Pattern(regexp = LINK, message = LINK_MESSAGE) String imageUrl,
        String imageDescription,
        String article,
        @Pattern(regexp = LINK, message = LINK_MESSAGE) String articleUrl,
        Boolean published,
        Long version
) {

    /** The website turns these into links, so no "javascript:" and the like. */
    private static final String LINK = "(https?://\\S+)?";
    private static final String LINK_MESSAGE =
            "must be a full address that starts with https://";

    ProjectDetails details() {
        return new ProjectDetails(
                name,
                orEmpty(status),
                summary,
                orEmpty(technologies),
                orEmpty(codeUrl),
                orEmpty(imageUrl),
                orEmpty(imageDescription),
                orEmpty(article),
                orEmpty(articleUrl)
        );
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}
