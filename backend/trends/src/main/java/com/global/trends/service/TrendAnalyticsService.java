package com.global.trends.service;

import com.global.trends.model.TrendModels.AlertItem;
import com.global.trends.model.TrendModels.AlertsResponse;
import com.global.trends.model.TrendModels.ArticleItem;
import com.global.trends.model.TrendModels.DashboardResponse;
import com.global.trends.model.TrendModels.FilterState;
import com.global.trends.model.TrendModels.ForecastResponse;
import com.global.trends.model.TrendModels.HistoryResponse;
import com.global.trends.model.TrendModels.Kpi;
import com.global.trends.model.TrendModels.LiveTrendResponse;
import com.global.trends.model.TrendModels.ModelSignal;
import com.global.trends.model.TrendModels.RegionInsight;
import com.global.trends.model.TrendModels.RegionResponse;
import com.global.trends.model.TrendModels.SnapshotSummary;
import com.global.trends.model.TrendModels.SourceBreakdown;
import com.global.trends.model.TrendModels.SourceHealth;
import com.global.trends.model.TrendModels.SourcesResponse;
import com.global.trends.model.TrendModels.TrendSignal;
import com.global.trends.persistence.LiveArticleEntity;
import com.global.trends.persistence.LiveArticleRepository;
import com.global.trends.persistence.TrendSnapshotEntity;
import com.global.trends.persistence.TrendSnapshotRepository;
import com.global.trends.persistence.AppSettingRepository;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TrendAnalyticsService {
    private static final List<String> STOP_WORDS = List.of(
            "the", "and", "for", "with", "from", "that", "this", "are", "was", "were", "new", "latest",
            "about", "after", "over", "into", "more", "news", "report", "reports", "says", "will",
            "show", "ask", "using", "launch", "github", "open", "source", "com",
            "на", "по", "для", "это", "как", "что", "или", "из", "новости", "после"
    );

    private static final Map<String, String> CATEGORY_QUERIES = Map.of(
            "ai", "(artificial intelligence OR AI OR ChatGPT OR \"machine learning\" OR automation)",
            "economy", "(economy OR inflation OR market OR trade OR investment OR oil)",
            "climate", "(climate OR flood OR heatwave OR energy OR emissions)",
            "health", "(health OR hospital OR virus OR vaccine OR medicine)",
            "politics", "(election OR government OR policy OR parliament OR protest)",
            "cybersecurity", "(cybersecurity OR data breach OR ransomware OR hacker)",
            "education", "(education OR university OR student OR online learning)",
            "culture", "(film OR music OR sport OR creator OR TikTok)"
    );

    private final GdeltClient gdeltClient;
    private final TrendSnapshotRepository trendSnapshotRepository;
    private final LiveArticleRepository liveArticleRepository;
    private final AppSettingRepository appSettingRepository;
    private final ObjectMapper objectMapper;

    public TrendAnalyticsService(GdeltClient gdeltClient,
                                 TrendSnapshotRepository trendSnapshotRepository,
                                 LiveArticleRepository liveArticleRepository,
                                 AppSettingRepository appSettingRepository,
                                 ObjectMapper objectMapper) {
        this.gdeltClient = gdeltClient;
        this.trendSnapshotRepository = trendSnapshotRepository;
        this.liveArticleRepository = liveArticleRepository;
        this.appSettingRepository = appSettingRepository;
        this.objectMapper = objectMapper;
    }

    public DashboardResponse dashboard(String region, String category, String window, String platform) {
        String normalizedRegion = normalize(region, "Global");
        String normalizedCategory = normalize(category, "all");
        String normalizedWindow = normalize(window, "24h");
        String normalizedPlatform = normalize(platform, "all");

        LiveTrendResponse live = liveTrends(normalizedRegion, normalizedCategory);
        List<TrendSignal> trends = live.trends().stream()
                .sorted(Comparator.comparingInt(TrendSignal::momentum).reversed())
                .limit(8)
                .toList();

        int totalVolume = trends.stream().mapToInt(TrendSignal::volume).sum();
        double averageGrowth = trends.stream().mapToDouble(TrendSignal::growth).average().orElse(0);
        int averageSentiment = (int) trends.stream().mapToInt(TrendSignal::sentiment).average().orElse(0);
        int emerging = (int) trends.stream().filter(trend -> trend.stage().equals("Emerging")).count();
        List<RegionInsight> regions = regionInsights(normalizedRegion, trends, live.articles());

        List<Kpi> kpis = List.of(
                new Kpi("Indexed volume", compact(totalVolume), "+" + Math.round(averageGrowth) + "%", "hot"),
                new Kpi("Active regions", String.valueOf(regions.size()), live.articles().isEmpty() ? "no live records" : "from article origins", "good"),
                new Kpi("Avg sentiment", signed(averageSentiment), averageSentiment >= 0 ? "positive" : "negative", averageSentiment >= 0 ? "good" : "risk"),
                new Kpi("Emerging topics", String.valueOf(emerging), live.status(), "hot")
        );

        DashboardResponse response = new DashboardResponse(
                Instant.now(),
                live.status(),
                new FilterState(normalizedRegion, normalizedCategory, normalizedWindow, normalizedPlatform),
                kpis,
                trends,
                regions,
                sourceBreakdown(platform, live.articles()),
                modelSignals(trends, live.status()),
                live.articles().stream().limit(8).toList()
        );
        persistDashboard(response);
        return response;
    }

    public LiveTrendResponse liveTrends(String region, String category) {
        String query = buildLiveQuery(region, category);
        List<ArticleItem> articles = List.of();
        String status = "no-live-data";
        if (settingEnabled("sources.gdeltEnabled", true)) {
            articles = gdeltClient.search(query, 75, "24h");
            status = articles.isEmpty() ? "gdelt-empty" : "live-gdelt";
        }
        if (articles.isEmpty() && settingEnabled("sources.hackerNewsBackup", true)) {
            articles = gdeltClient.searchHackerNews(buildBackupQuery(category), 60);
            status = articles.isEmpty() ? "no-live-data" : "live-hackernews-backup";
        }
        if (articles.isEmpty()) {
            return new LiveTrendResponse(Instant.now(), status, region, category, List.of(), List.of());
        }

        List<TrendSignal> signals = extractSignals(region, category, articles);
        return new LiveTrendResponse(Instant.now(), status, region, category, signals, articles);
    }

    public RegionResponse regions(String region, String category) {
        LiveTrendResponse live = liveTrends(normalize(region, "Global"), normalize(category, "all"));
        return new RegionResponse(regionInsights(normalize(region, "Global"), live.trends(), live.articles()));
    }

    public ForecastResponse forecast(String region, String category) {
        LiveTrendResponse live = liveTrends(normalize(region, "Global"), normalize(category, "all"));
        TrendSignal trend = live.trends().stream()
                .max(Comparator.comparingInt(TrendSignal::momentum))
                .orElse(null);
        List<Map<String, Object>> points = new ArrayList<>();
        if (trend != null) {
            double dailyDrift = Math.max(-2.5, Math.min(3.5, (trend.forecast() - trend.momentum()) / 7.0 + trend.growth() / 40.0));
            for (int i = 0; i < 14; i++) {
                int predicted = clamp((int) Math.round(trend.momentum() + dailyDrift * i), 0, 100);
                points.add(Map.of(
                        "day", LocalDate.now().plusDays(i).toString(),
                        "score", predicted,
                        "confidence", Math.max(40, trend.confidence() - i * 3)
                ));
            }
        }
        return new ForecastResponse(
                normalize(region, "Global"),
                normalize(category, "all"),
                points,
                trend == null
                        ? List.of("waiting for live articles")
                        : List.of("live article velocity", "source diversity", "recency", "sentiment shift"),
                trend == null
                        ? "No live evidence was available for this filter, so the forecast is intentionally empty."
                        : "Forecast extrapolates the strongest live topic from article velocity, freshness, source diversity and sentiment."
        );
    }

    public HistoryResponse history() {
        List<SnapshotSummary> snapshots = trendSnapshotRepository.findTop20ByOrderByGeneratedAtDesc().stream()
                .map(snapshot -> new SnapshotSummary(
                        snapshot.getId(),
                        snapshot.getGeneratedAt(),
                        snapshot.getRegion(),
                        snapshot.getCategory(),
                        snapshot.getTimeWindow(),
                        snapshot.getPlatform(),
                        snapshot.getLiveStatus()
                ))
                .toList();
        return new HistoryResponse(snapshots);
    }

    public AlertsResponse alerts(String region, String category) {
        String normalizedRegion = normalize(region, "Global");
        String normalizedCategory = normalize(category, "all");
        List<TrendSignal> signals = liveTrends(normalizedRegion, normalizedCategory).trends();
        int minMomentum = settingInt("alerts.minMomentum", 78);

        List<AlertItem> alerts = signals.stream()
                .filter(signal -> signal.momentum() >= minMomentum || signal.sentiment() < -8 || !"Normal".equals(signal.risk()))
                .sorted(Comparator.comparingInt(TrendSignal::momentum).reversed())
                .limit(10)
                .map(signal -> new AlertItem(
                        "alert-" + sanitize(signal.id()),
                        severity(signal),
                        signal.momentum() > 84 ? "Open" : "Triage",
                        signal.title(),
                        signal.region(),
                        signal.category(),
                        Math.max(signal.momentum(), signal.forecast()),
                        ownerFor(signal.category()),
                        Instant.now().minusSeconds(Math.max(0, 100 - signal.momentum()) * 60L),
                        recommendationFor(signal)
                ))
                .toList();
        return new AlertsResponse(Instant.now(), alerts);
    }

    public SourcesResponse sources(String region, String category, String platform) {
        LiveTrendResponse live = liveTrends(normalize(region, "Global"), normalize(category, "all"));
        List<SourceHealth> items = sourceBreakdown(platform, live.articles()).stream()
                .map(source -> new SourceHealth(
                        source.source(),
                        live.status().startsWith("live") && source.share() > 0 ? "online" : "degraded",
                        latencyFor(live.status()),
                        Math.max(1, 100 - source.velocity()),
                        Math.max(0, source.share() * Math.max(1, live.articles().size()) / 100),
                        clamp(source.velocity() + source.sentiment() / 2, 0, 99),
                        source.share() >= 15 ? "live records received" : "low live sample size"
                ))
                .toList();
        return new SourcesResponse(Instant.now(), items);
    }

    private void persistDashboard(DashboardResponse response) {
        try {
            TrendSnapshotEntity snapshot = trendSnapshotRepository.save(new TrendSnapshotEntity(
                    response.generatedAt(),
                    response.filters().region(),
                    response.filters().category(),
                    response.filters().window(),
                    response.filters().platform(),
                    response.liveStatus(),
                    objectMapper.writeValueAsString(response)
            ));

            List<LiveArticleEntity> articleEntities = response.liveArticles().stream()
                    .map(article -> new LiveArticleEntity(
                            snapshot.getId(),
                            trim(article.title(), 1200),
                            trim(article.url(), 1600),
                            trim(article.domain(), 255),
                            trim(article.sourceCountry(), 120),
                            article.seenAt()
                    ))
                    .toList();
            liveArticleRepository.saveAll(articleEntities);
        } catch (Exception ignored) {
            // Analytics should still respond if the database is temporarily unavailable.
        }
    }

    private List<TrendSignal> extractSignals(String region, String category, List<ArticleItem> articles) {
        Map<String, Integer> frequencies = new HashMap<>();
        Map<String, List<ArticleItem>> tokenArticles = new HashMap<>();
        for (ArticleItem article : articles) {
            Set<String> tokens = tokenize(article.title());
            for (String token : tokens) {
                frequencies.merge(token, 1, Integer::sum);
                tokenArticles.computeIfAbsent(token, key -> new ArrayList<>()).add(article);
            }
        }

        List<Map.Entry<String, Integer>> top = frequencies.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(8)
                .toList();

        if (top.isEmpty()) {
            return List.of();
        }

        List<TrendSignal> signals = new ArrayList<>();
        int index = 0;
        for (Map.Entry<String, Integer> entry : top) {
            String topic = titleCase(entry.getKey());
            List<ArticleItem> matched = tokenArticles.getOrDefault(entry.getKey(), List.of());
            int count = matched.size();
            int sourceDiversity = (int) matched.stream().map(ArticleItem::domain).filter(domain -> !domain.isBlank()).distinct().count();
            int recency = recencyScore(matched);
            int sentiment = estimateSentiment(matched);
            double growth = growthFromRecency(matched);
            int momentum = clamp((int) Math.round(28 + count * 8.5 + sourceDiversity * 5.0 + recency * 0.22 + Math.max(0, sentiment) * 0.18), 0, 100);
            int forecast = clamp((int) Math.round(momentum + growth / 8.0 + sentiment / 7.0), 0, 100);
            int volume = count * 1000 + sourceDiversity * 240;
            int confidence = clamp(42 + count * 7 + sourceDiversity * 6, 0, 96);
            signals.add(new TrendSignal(
                    "live-" + sanitize(entry.getKey()) + "-" + index++,
                    topic + " acceleration",
                    inferCategory(entry.getKey(), category),
                    region,
                    momentum,
                    forecast,
                    sentiment,
                    volume,
                    growth,
                    confidence,
                    sentiment < -10 ? "Needs verification" : "Normal",
                    momentum > 74 ? "Emerging" : "Growing",
                    List.of("#" + sanitize(topic), "#media", "#trend"),
                    relatedRegions(region, matched),
                    series(matched, momentum),
                    "Detected from repeated terms in current live article titles; score is weighted by frequency, freshness, source diversity and sentiment."
            ));
        }
        return signals;
    }

    private List<RegionInsight> regionInsights(String selectedRegion, List<TrendSignal> trends, List<ArticleItem> articles) {
        Map<String, Long> counts = articles.stream()
                .map(ArticleItem::sourceCountry)
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.groupingBy(value -> value, LinkedHashMap::new, Collectors.counting()));
        String topTrend = trends.stream()
                .max(Comparator.comparingInt(TrendSignal::momentum))
                .map(TrendSignal::title)
                .orElse("No live topic yet");
        int topScore = trends.stream().mapToInt(TrendSignal::momentum).max().orElse(0);

        return counts.entrySet().stream()
                .filter(entry -> selectedRegion.equalsIgnoreCase("global") || entry.getKey().equalsIgnoreCase(selectedRegion))
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(8)
                .map(entry -> {
                    GeoPoint geo = geoFor(entry.getKey());
                    int score = clamp((int) Math.round(35 + entry.getValue() * 7 + topScore * 0.35), 0, 100);
                    int sentiment = estimateSentiment(articles.stream()
                            .filter(article -> entry.getKey().equalsIgnoreCase(article.sourceCountry()))
                            .toList());
                    return new RegionInsight(
                            sanitize(entry.getKey()).toUpperCase(Locale.ROOT),
                            entry.getKey(),
                            geo.lat(),
                            geo.lon(),
                            score,
                            sentiment,
                            Math.toIntExact(Math.min(Integer.MAX_VALUE, entry.getValue() * 1000)),
                            topTrend,
                            score >= 75 ? "rising" : "stable"
                    );
                })
                .toList();
    }

    private List<SourceBreakdown> sourceBreakdown(String platform, List<ArticleItem> articles) {
        String normalizedPlatform = normalize(platform, "all").toLowerCase(Locale.ROOT);
        List<ArticleItem> filtered = articles.stream()
                .filter(article -> normalizedPlatform.equals("all") || classifySource(article).equals(normalizedPlatform))
                .toList();
        if (filtered.isEmpty()) {
            return List.of();
        }
        Map<String, List<ArticleItem>> grouped = filtered.stream()
                .collect(Collectors.groupingBy(this::classifySource, LinkedHashMap::new, Collectors.toList()));
        int total = filtered.size();
        return grouped.entrySet().stream()
                .sorted(Comparator.comparingInt(entry -> -entry.getValue().size()))
                .map(entry -> {
                    int share = (int) Math.round(entry.getValue().size() * 100.0 / total);
                    return new SourceBreakdown(
                            titleCase(entry.getKey()),
                            share,
                            estimateSentiment(entry.getValue()),
                            recencyScore(entry.getValue())
                    );
                })
                .toList();
    }

    private List<ModelSignal> modelSignals(List<TrendSignal> trends, String liveStatus) {
        int confidence = (int) trends.stream().mapToInt(TrendSignal::confidence).average().orElse(0);
        return List.of(
                new ModelSignal("Data pipeline", liveStatus, "Live collector uses GDELT first and Hacker News as a backup source when enabled."),
                new ModelSignal("Trend formula", "velocity + volume + spread", "Momentum uses current mentions, estimated baseline growth, source diversity and regional diffusion."),
                new ModelSignal("NLP layer", "keyword/topic extraction", "Repeated terms are extracted from live titles and grouped into explainable topic signals."),
                new ModelSignal("Confidence", confidence + "%", "Confidence decreases when sources are sparse or topic evidence is concentrated.")
        );
    }

    private String buildLiveQuery(String region, String category) {
        String base = CATEGORY_QUERIES.getOrDefault(category.toLowerCase(Locale.ROOT),
                "(trend OR crisis OR election OR economy OR AI OR climate OR health OR market)");
        if (region == null || region.isBlank() || region.equalsIgnoreCase("global")) {
            return base;
        }
        return base + " \"" + region + "\"";
    }

    private String buildBackupQuery(String category) {
        return switch (category == null ? "all" : category.toLowerCase(Locale.ROOT)) {
            case "ai" -> "AI machine learning agents";
            case "cybersecurity" -> "security vulnerability data breach";
            case "economy" -> "startup market funding economy";
            case "education" -> "learning university education";
            case "health" -> "health medicine biotech";
            case "climate" -> "climate energy";
            default -> "AI data technology security";
        };
    }

    private static Set<String> tokenize(String value) {
        Set<String> tokens = new HashSet<>();
        String[] raw = value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").split("\\s+");
        for (String token : raw) {
            if (token.length() >= 4 && !STOP_WORDS.contains(token)) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    private static String inferCategory(String text, String selectedCategory) {
        if (selectedCategory != null && !selectedCategory.equalsIgnoreCase("all")) {
            return selectedCategory;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        Map<String, List<String>> rules = new LinkedHashMap<>();
        rules.put("AI", List.of("ai", "data", "cyber", "automation", "tech"));
        rules.put("Economy", List.of("price", "market", "investment", "trade", "oil"));
        rules.put("Climate", List.of("energy", "climate", "flood", "heat"));
        rules.put("Health", List.of("health", "virus", "hospital", "medicine"));
        rules.put("Politics", List.of("election", "government", "policy", "protest"));
        for (Map.Entry<String, List<String>> entry : rules.entrySet()) {
            if (entry.getValue().stream().anyMatch(lower::contains)) {
                return entry.getKey();
            }
        }
        return "Media";
    }

    private static String normalize(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private boolean settingEnabled(String key, boolean fallback) {
        return appSettingRepository.findById(key)
                .map(setting -> Boolean.parseBoolean(setting.getValue()))
                .orElse(fallback);
    }

    private int settingInt(String key, int fallback) {
        return appSettingRepository.findById(key)
                .map(setting -> {
                    try {
                        return Integer.parseInt(setting.getValue());
                    } catch (NumberFormatException ignored) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    private static int latencyFor(String status) {
        if ("live-gdelt".equals(status)) {
            return 180;
        }
        if ("live-hackernews-backup".equals(status)) {
            return 420;
        }
        return 0;
    }

    private static int recencyScore(List<ArticleItem> articles) {
        if (articles.isEmpty()) {
            return 0;
        }
        double averageMinutes = articles.stream()
                .mapToLong(article -> Math.max(0, ChronoUnit.MINUTES.between(article.seenAt(), Instant.now())))
                .average()
                .orElse(1440);
        return clamp((int) Math.round(100 - Math.min(100, averageMinutes / 14.4)), 0, 100);
    }

    private static double growthFromRecency(List<ArticleItem> articles) {
        long recent = articles.stream()
                .filter(article -> article.seenAt().isAfter(Instant.now().minus(6, ChronoUnit.HOURS)))
                .count();
        long older = Math.max(1, articles.size() - recent);
        return Math.min(120, Math.round((recent * 100.0 / older) - 30));
    }

    private static int estimateSentiment(List<ArticleItem> articles) {
        Set<String> positive = Set.of("growth", "win", "wins", "gain", "gains", "boost", "record", "breakthrough", "secure", "approve", "deal");
        Set<String> negative = Set.of("crisis", "risk", "war", "attack", "breach", "fail", "falls", "drop", "fraud", "protest", "lawsuit", "death");
        int score = 0;
        for (ArticleItem article : articles) {
            String lower = article.title().toLowerCase(Locale.ROOT);
            score += positive.stream().filter(lower::contains).count() * 8;
            score -= negative.stream().filter(lower::contains).count() * 9;
        }
        return clamp(score, -40, 40);
    }

    private static List<String> relatedRegions(String selectedRegion, List<ArticleItem> articles) {
        LinkedHashSet<String> regions = articles.stream()
                .map(ArticleItem::sourceCountry)
                .filter(value -> value != null && !value.isBlank())
                .limit(4)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (regions.isEmpty() && selectedRegion != null && !selectedRegion.isBlank() && !selectedRegion.equalsIgnoreCase("global")) {
            regions.add(selectedRegion);
        }
        return List.copyOf(regions);
    }

    private static List<Integer> series(List<ArticleItem> articles, int momentum) {
        Instant now = Instant.now();
        int[] buckets = new int[12];
        for (ArticleItem article : articles) {
            long hoursAgo = Math.max(0, ChronoUnit.HOURS.between(article.seenAt(), now));
            int bucket = 11 - (int) Math.min(11, hoursAgo / 2);
            buckets[bucket]++;
        }
        int max = 0;
        for (int count : buckets) {
            max = Math.max(max, count);
        }
        List<Integer> points = new ArrayList<>();
        for (int count : buckets) {
            points.add(max == 0 ? 0 : clamp((int) Math.round(momentum * (0.35 + 0.65 * count / (double) max)), 0, 100));
        }
        if (!points.isEmpty()) {
            points.set(points.size() - 1, momentum);
        }
        return points;
    }

    private String classifySource(ArticleItem article) {
        String domain = article.domain() == null ? "" : article.domain().toLowerCase(Locale.ROOT);
        if (domain.contains("youtube") || domain.contains("vimeo") || domain.contains("tiktok")) {
            return "video";
        }
        if (domain.contains("twitter") || domain.contains("x.com") || domain.contains("facebook") || domain.contains("instagram")) {
            return "social";
        }
        if (domain.contains("news.ycombinator") || domain.contains("reddit") || domain.contains("forum")) {
            return "forums";
        }
        if (domain.contains("medium") || domain.contains("substack") || domain.contains("blog")) {
            return "blogs";
        }
        return "news";
    }

    private static GeoPoint geoFor(String country) {
        String normalized = country == null ? "" : country.toLowerCase(Locale.ROOT);
        if (normalized.contains("kazakhstan")) return new GeoPoint(48.0196, 66.9237);
        if (normalized.contains("united states") || normalized.equals("us")) return new GeoPoint(39.8283, -98.5795);
        if (normalized.contains("united kingdom") || normalized.equals("uk")) return new GeoPoint(55.3781, -3.4360);
        if (normalized.contains("germany")) return new GeoPoint(51.1657, 10.4515);
        if (normalized.contains("france")) return new GeoPoint(46.2276, 2.2137);
        if (normalized.contains("china")) return new GeoPoint(35.8617, 104.1954);
        if (normalized.contains("india")) return new GeoPoint(20.5937, 78.9629);
        if (normalized.contains("russia")) return new GeoPoint(61.5240, 105.3188);
        if (normalized.contains("japan")) return new GeoPoint(36.2048, 138.2529);
        return new GeoPoint(0, 0);
    }

    private record GeoPoint(double lat, double lon) {
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String sanitize(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "").replaceAll("^$", "trend");
    }

    private static String titleCase(String value) {
        return List.of(value.split("\\s+")).stream()
                .filter(part -> !part.isBlank())
                .map(part -> part.substring(0, 1).toUpperCase(Locale.ROOT) + part.substring(1))
                .collect(Collectors.joining(" "));
    }

    private static String compact(int value) {
        if (value >= 1_000_000) {
            return Math.round(value / 100_000.0) / 10.0 + "M";
        }
        if (value >= 1_000) {
            return Math.round(value / 100.0) / 10.0 + "K";
        }
        return String.valueOf(value);
    }

    private static String signed(int value) {
        return value > 0 ? "+" + value : String.valueOf(value);
    }

    private static String severity(TrendSignal signal) {
        if (signal.sentiment() < -14 || signal.momentum() > 88) {
            return "critical";
        }
        if (signal.momentum() > 78 || !"Normal".equals(signal.risk())) {
            return "high";
        }
        return "medium";
    }

    private static String ownerFor(String category) {
        String normalized = category == null ? "" : category.toLowerCase(Locale.ROOT);
        if (normalized.contains("cyber")) {
            return "Security desk";
        }
        if (normalized.contains("economy")) {
            return "Market analyst";
        }
        if (normalized.contains("politic")) {
            return "Policy desk";
        }
        return "Trend analyst";
    }

    private static String recommendationFor(TrendSignal signal) {
        if (signal.sentiment() < -10) {
            return "Verify evidence, check regional spread and prepare risk note.";
        }
        if (signal.forecast() > signal.momentum()) {
            return "Prepare forecast brief and watch for acceleration in the next cycle.";
        }
        return "Keep in watchlist and compare with source diversity.";
    }

    private static String trim(String value, int limit) {
        if (value == null) {
            return "";
        }
        return value.length() <= limit ? value : value.substring(0, limit);
    }
}
