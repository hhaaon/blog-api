package com.hao.blog.project.api;

import com.hao.blog.project.persistence.ProjectEntity;

import java.util.List;

public record ProjectListResponse(List<ProjectResponse> items) {

    static ProjectListResponse of(List<ProjectEntity> projects) {
        return new ProjectListResponse(
                projects.stream()
                        .map(ProjectResponse::from)
                        .toList()
        );
    }
}
