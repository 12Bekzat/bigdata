package com.global.trends.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class TrendModels {
    private TrendModels() {
    }

    public record DashboardResponse(
            Instant generatedAt,
            String liveStatus,
            FilterState filters,
            List<Kpi> kpis,
            List<TrendSignal> trends,
            List<RegionInsight> regions,
            List<SourceBreakdown> sources,
            List<ModelSignal> modelSignals,
            List<ArticleItem> liveArticles
    ) {
    }

    public record FilterState(String region, String category, String window, String platform) {
    }

    public record Kpi(String label, String value, String delta, String tone) {
    }

    public record TrendSignal(
            String id,
            String title,
            String category,
            String region,
            int momentum,
            int forecast,
            int sentiment,
            int volume,
            double growth,
            int confidence,
            String risk,
            String stage,
            List<String> hashtags,
            List<String> relatedRegions,
            List<Integer> series,
            String explanation
    ) {
    }

    public record RegionInsight(
            String code,
            String name,
            double lat,
            double lon,
            int trendScore,
            int sentiment,
            int volume,
            String topTrend,
            String forecast
    ) {
    }

    public record SourceBreakdown(String source, int share, int sentiment, int velocity) {
    }

    public record ModelSignal(String name, String value, String description) {
    }

    public record ArticleItem(String title, String url, String domain, String sourceCountry, Instant seenAt) {
    }

    public record LiveTrendResponse(
            Instant generatedAt,
            String status,
            String region,
            String category,
            List<TrendSignal> trends,
            List<ArticleItem> articles
    ) {
    }

    public record RegionResponse(List<RegionInsight> regions) {
    }

    public record ForecastResponse(
            String region,
            String category,
            List<Map<String, Object>> points,
            List<String> drivers,
            String explanation
    ) {
    }

    public record SnapshotSummary(
            Long id,
            Instant generatedAt,
            String region,
            String category,
            String window,
            String platform,
            String liveStatus
    ) {
    }

    public record HistoryResponse(List<SnapshotSummary> snapshots) {
    }

    public record AlertItem(
            String id,
            String severity,
            String status,
            String title,
            String region,
            String category,
            int score,
            String owner,
            Instant createdAt,
            String recommendation
    ) {
    }

    public record AlertsResponse(Instant generatedAt, List<AlertItem> alerts) {
    }

    public record SourceHealth(
            String source,
            String status,
            int latencyMs,
            int freshnessMinutes,
            int records,
            int quality,
            String issue
    ) {
    }

    public record SourcesResponse(Instant generatedAt, List<SourceHealth> sources) {
    }
}
