package com.global.trends.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "trend_snapshots")
public class TrendSnapshotEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant generatedAt;

    @Column(nullable = false, length = 80)
    private String region;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(nullable = false, length = 30)
    private String timeWindow;

    @Column(nullable = false, length = 80)
    private String platform;

    @Column(nullable = false, length = 80)
    private String liveStatus;

    @Column(nullable = false, columnDefinition = "text")
    private String payloadJson;

    protected TrendSnapshotEntity() {
    }

    public TrendSnapshotEntity(Instant generatedAt, String region, String category, String timeWindow,
                               String platform, String liveStatus, String payloadJson) {
        this.generatedAt = generatedAt;
        this.region = region;
        this.category = category;
        this.timeWindow = timeWindow;
        this.platform = platform;
        this.liveStatus = liveStatus;
        this.payloadJson = payloadJson;
    }

    public Long getId() {
        return id;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public String getRegion() {
        return region;
    }

    public String getCategory() {
        return category;
    }

    public String getTimeWindow() {
        return timeWindow;
    }

    public String getPlatform() {
        return platform;
    }

    public String getLiveStatus() {
        return liveStatus;
    }
}
