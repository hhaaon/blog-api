package com.hao.blog.project.api;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.hao.blog.project.application.ProjectDetails;
import com.hao.blog.project.persistence.ProjectEntity;

import java.time.Instant;

/**
 * @param publishedAt null for a draft
 * @param version     send it back when updating, so that a newer change is not
 *                    overwritten
 */
public record ProjectResponse(
        Long id,
        @JsonUnwrapped ProjectDetails details,
        Instant publishedAt,
        Instant updatedAt,
        Long version
) {

    static ProjectResponse from(ProjectEntity project) {
        return new ProjectResponse(
                project.getId(),
                project.getDetails(),
                project.getPublishedAt(),
                project.getUpdatedAt(),
                project.getVersion()
        );
    }
}
