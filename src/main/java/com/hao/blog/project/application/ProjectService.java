package com.hao.blog.project.application;

import com.hao.blog.project.persistence.ProjectEntity;
import com.hao.blog.project.persistence.ProjectJpaRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;

/** The projects on the website. SecurityConfig lets only admins change them. */
@Service
public class ProjectService {

    private static final String CHANGED =
            "The project was changed after you opened it";

    private final ProjectJpaRepository repository;
    private final Clock clock;

    public ProjectService(ProjectJpaRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** In the order the author chose, like findAll. */
    public List<ProjectEntity> findPublished() {
        return repository.findByPublishedAtIsNotNullOrderByPositionAscIdAsc();
    }

    /** Drafts too. */
    public List<ProjectEntity> findAll() {
        return repository.findAllByOrderByPositionAscIdAsc();
    }

    /** A new project goes to the end of the list. */
    @Transactional
    public ProjectEntity create(ProjectDetails details, boolean published) {
        return repository.save(new ProjectEntity(
                details,
                repository.nextPosition(),
                published ? now() : null
        ));
    }

    /**
     * @param published true to publish, false to turn back into a draft, null
     *                  to leave as it is
     * @param version   the version the author started from, so that a newer
     *                  change is not overwritten; null to skip that check
     */
    @Transactional
    public ProjectEntity update(
            Long id,
            ProjectDetails details,
            Boolean published,
            Long version
    ) {
        ProjectEntity project = find(id);

        if (version != null && !version.equals(project.getVersion())) {
            throw new ProjectConflictException(CHANGED);
        }

        project.update(details, publishedAt(project, published));

        try {
            // Write now, so the result has the new version and time.
            return repository.saveAndFlush(project);
        } catch (OptimisticLockingFailureException exception) {
            // Another change was saved at the same moment.
            throw new ProjectConflictException(CHANGED);
        }
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(find(id));
    }

    /** @param ids every project, drafts included, in the new order */
    @Transactional
    public void reorder(List<Long> ids) {
        List<Long> existing = repository.findAll()
                .stream()
                .map(ProjectEntity::getId)
                .toList();

        if (ids.size() != existing.size()
                || !new HashSet<>(ids).equals(new HashSet<>(existing))) {
            throw new ProjectConflictException(
                    "The list of projects has changed. Load it again"
            );
        }

        for (int position = 0; position < ids.size(); position++) {
            repository.moveTo(ids.get(position), position);
        }
    }

    private ProjectEntity find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
    }

    /** Editing a published project keeps the date it was first published. */
    private Instant publishedAt(ProjectEntity project, Boolean published) {
        boolean isPublished = project.getPublishedAt() != null;

        if (published == null || published == isPublished) {
            return project.getPublishedAt();
        }

        return published ? now() : null;
    }

    /** As precise as PostgreSQL, so a saved time reads back the same. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
