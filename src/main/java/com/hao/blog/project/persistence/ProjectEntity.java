package com.hao.blog.project.persistence;

import com.hao.blog.project.application.ProjectDetails;
import jakarta.persistence.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "projects")
public class ProjectEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Embedded
    private ProjectDetails details;

    /** Lowest first. Changed only by ProjectJpaRepository.moveTo. */
    @Column(nullable = false, updatable = false)
    private int position;

    /** Null for a draft. */
    @Column(name = "published_at")
    private Instant publishedAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected ProjectEntity() {
    }

    public ProjectEntity(
            ProjectDetails details,
            int position,
            Instant publishedAt
    ) {
        this.details = details;
        this.position = position;
        this.publishedAt = publishedAt;
    }

    public void update(ProjectDetails details, Instant publishedAt) {
        this.details = details;
        this.publishedAt = publishedAt;
    }

    public Long getId() {
        return id;
    }

    public ProjectDetails getDetails() {
        return details;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
