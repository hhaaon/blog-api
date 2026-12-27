package com.hao.blog.project.api;

import com.hao.blog.project.application.ProjectService;
import com.hao.blog.project.persistence.ProjectEntity;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

/** Reading is public; SecurityConfig lets only admins do the rest. */
@RestController
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    /** All at once: a portfolio is short, and the website shows every one. */
    @GetMapping("/projects")
    public ProjectListResponse findPublished() {
        return ProjectListResponse.of(projectService.findPublished());
    }

    /** Drafts too. */
    @GetMapping("/admin/projects")
    public ProjectListResponse findAll() {
        return ProjectListResponse.of(projectService.findAll());
    }

    @PostMapping("/projects")
    public ResponseEntity<ProjectResponse> create(
            @Valid @RequestBody ProjectRequest request
    ) {
        ProjectEntity project = projectService.create(
                request.details(),
                !Boolean.FALSE.equals(request.published())
        );

        return ResponseEntity
                .created(URI.create("/projects/" + project.getId()))
                .body(ProjectResponse.from(project));
    }

    @PutMapping("/projects/{id}")
    public ProjectResponse update(
            @PathVariable Long id,
            @Valid @RequestBody ProjectRequest request
    ) {
        return ProjectResponse.from(projectService.update(
                id,
                request.details(),
                request.published(),
                request.version()
        ));
    }

    @DeleteMapping("/projects/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        projectService.delete(id);

        return ResponseEntity.noContent().build();
    }

    @PutMapping("/admin/projects/order")
    public ResponseEntity<Void> reorder(
            @Valid @RequestBody ProjectOrderRequest request
    ) {
        projectService.reorder(request.ids());

        return ResponseEntity.noContent().build();
    }
}
