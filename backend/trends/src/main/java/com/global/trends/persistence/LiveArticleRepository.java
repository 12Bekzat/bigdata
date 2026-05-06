package com.global.trends.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LiveArticleRepository extends JpaRepository<LiveArticleEntity, Long> {
}
