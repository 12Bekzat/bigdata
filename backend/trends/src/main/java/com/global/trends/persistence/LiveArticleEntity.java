package com.global.trends.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "live_articles")
public class LiveArticleEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long snapshotId;

    @Column(nullable = false, length = 1200)
    private String title;

    @Column(nullable = false, length = 1600)
    private String url;

    @Column(length = 255)
    private String domain;

    @Column(length = 120)
    private String sourceCountry;

    @Column(nullable = false)
    private Instant seenAt;

    protected LiveArticleEntity() {
    }

    public LiveArticleEntity(Long snapshotId, String title, String url, String domain, String sourceCountry, Instant seenAt) {
        this.snapshotId = snapshotId;
        this.title = title;
        this.url = url;
        this.domain = domain;
        this.sourceCountry = sourceCountry;
        this.seenAt = seenAt;
    }
}
