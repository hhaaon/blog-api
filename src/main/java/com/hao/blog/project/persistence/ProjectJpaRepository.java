package com.hao.blog.project.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProjectJpaRepository
        extends JpaRepository<ProjectEntity, Long> {

    List<ProjectEntity> findAllByOrderByPositionAscIdAsc();

    List<ProjectEntity> findByPublishedAtIsNotNullOrderByPositionAscIdAsc();

    @Query("select coalesce(max(p.position), -1) + 1 from ProjectEntity p")
    int nextPosition();

    /**
     * Leaves the version alone, so that moving a project does not get in the
     * way of someone who is editing its text.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ProjectEntity p set p.position = :position where p.id = :id")
    void moveTo(Long id, int position);
}
