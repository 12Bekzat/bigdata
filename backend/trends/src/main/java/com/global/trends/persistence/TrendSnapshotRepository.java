package com.global.trends.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrendSnapshotRepository extends JpaRepository<TrendSnapshotEntity, Long> {
    List<TrendSnapshotEntity> findTop20ByOrderByGeneratedAtDesc();
}
