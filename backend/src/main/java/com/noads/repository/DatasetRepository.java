package com.noads.repository;

import com.noads.entity.Dataset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface DatasetRepository extends JpaRepository<Dataset, Long> {

    /** All versions of every Dataset in a project, newest upload first. */
    List<Dataset> findByProjectIdOrderByUploadedAtDesc(Long projectId);

    /** Highest existing version for a logical filename in a project, or empty. */
    @Query("select max(d.version) from Dataset d where d.projectId = ?1 and d.logicalName = ?2")
    Optional<Integer> findMaxVersion(Long projectId, String logicalName);

    long countByProjectId(Long projectId);
}
