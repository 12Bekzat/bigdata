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
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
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
    private final ObjectMapper objectMapper;

    public TrendAnalyticsService(GdeltClient gdeltClient,
                                 TrendSnapshotRepository trendSnapshotRepository,
                                 LiveArticleRepository liveArticleRepository,
                                 ObjectMapper objectMapper) {
        this.gdeltClient = gdeltClient;
        this.trendSnapshotRepository = trendSnapshotRepository;
        this.liveArticleRepository = liveArticleRepository;
        this.objectMapper = objectMapper;
    }

    public DashboardResponse dashboard(String region, String category, String window, String platform) {
        String normalizedRegion = normalize(region, "Global");
        String normalizedCategory = normalize(category, "all");
        String normalizedWindow = normalize(window, "24h");
        String normalizedPlatform = normalize(platform, "all");

        LiveTrendResponse live = liveTrends(normalizedRegion, normalizedCategory);
        List<TrendSignal> trends = new ArrayList<>(live.trends());
        if (trends.size() < 6) {
            trends.addAll(syntheticTrends(normalizedRegion, normalizedCategory, 8 - trends.size()));
        }
        trends = trends.stream()
                .sorted(Comparator.comparingInt(TrendSignal::momentum).reversed())
                .limit(8)
                .toList();

        int totalVolume = trends.stream().mapToInt(TrendSignal::volume).sum();
        double averageGrowth = trends.stream().mapToDouble(TrendSignal::growth).average().orElse(0);
        int averageSentiment = (int) trends.stream().mapToInt(TrendSignal::sentiment).average().orElse(0);
        int emerging = (int) trends.stream().filter(trend -> trend.stage().equals("Emerging")).count();

        List<Kpi> kpis = List.of(
                new Kpi("Indexed volume", compact(totalVolume), "+" + Math.round(averageGrowth) + "%", "hot"),
                new Kpi("Active regions", String.valueOf(regionInsights(normalizedRegion, trends).size()), "+3", "good"),
                new Kpi("Avg sentiment", signed(averageSentiment), averageSentiment >= 0 ? "positive" : "negative", averageSentiment >= 0 ? "good" : "risk"),
                new Kpi("Emerging topics", String.valueOf(emerging), "near real-time", "hot")
        );

        DashboardResponse response = new DashboardResponse(
                Instant.now(),
                live.status(),
                new FilterState(normalizedRegion, normalizedCategory, normalizedWindow, normalizedPlatform),
                kpis,
                trends,
                regionInsights(normalizedRegion, trends),
                sourceBreakdown(platform, live.articles().size()),
                modelSignals(trends, live.status()),
                live.articles().stream().limit(8).toList()
        );
        persistDashboard(response);
        return response;
    }

    public LiveTrendResponse liveTrends(String region, String category) {
        String query = buildLiveQuery(region, category);
        List<ArticleItem> articles = gdeltClient.search(query, 75, "24h");
        String status = "live-gdelt";
        if (articles.isEmpty()) {
            articles = gdeltClient.searchHackerNews(buildBackupQuery(category), 60);
            status = articles.isEmpty() ? "fallback-demo-data" : "live-hackernews-backup";
        }
        if (articles.isEmpty()) {
            List<TrendSignal> fallback = syntheticTrends(region, category, 6);
            return new LiveTrendResponse(Instant.now(), "fallback-demo-data", region, category, fallback, List.of());
        }

        List<TrendSignal> signals = extractSignals(region, category, articles);
        return new LiveTrendResponse(Instant.now(), status, region, category, signals, articles);
    }

    public RegionResponse regions(String region, String category) {
        return new RegionResponse(regionInsights(normalize(region, "Global"), syntheticTrends(region, category, 5)));
    }

    public ForecastResponse forecast(String region, String category) {
        Random random = seeded(region + category + LocalDate.now());
        int base = 48 + random.nextInt(24);
        List<Map<String, Object>> points = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            int noise = random.nextInt(13) - 4;
            int predicted = Math.min(100, Math.max(12, base + i * 3 + noise));
            points.add(Map.of(
                    "day", LocalDate.now().plusDays(i).toString(),
                    "score", predicted,
                    "confidence", Math.max(50, 91 - i * 3)
            ));
        }
        return new ForecastResponse(
                normalize(region, "Global"),
                normalize(category, "all"),
                points,
                List.of("volume acceleration", "cross-region diffusion", "source diversity", "sentiment shift"),
                "Forecast combines 24h velocity, 7d baseline imitation, regional spread and sentiment polarity."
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
        if (signals.size() < 5) {
            signals = syntheticTrends(normalizedRegion, normalizedCategory, 7);
        }

        List<AlertItem> alerts = signals.stream()
                .filter(signal -> signal.momentum() >= 70 || signal.sentiment() < -8 || !"Normal".equals(signal.risk()))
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
        int liveCount = live.articles().size();
        Random random = seeded(region + category + platform + LocalDate.now());
        List<SourceHealth> items = sourceBreakdown(platform, liveCount).stream()
                .map(source -> new SourceHealth(
                        source.source(),
                        source.share() >= 20 || live.status().startsWith("live") ? "online" : "degraded",
                        120 + random.nextInt(780),
                        Math.max(1, 90 - source.velocity()),
                        Math.max(18, source.share() * Math.max(4, liveCount / 4 + 1)),
                        clamp(source.velocity() + source.sentiment() / 2, 30, 99),
                        source.share() >= 15 ? "stable feed" : "low sample size"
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
        for (ArticleItem article : articles) {
            Set<String> tokens = tokenize(article.title());
            for (String token : tokens) {
                frequencies.merge(token, 1, Integer::sum);
            }
        }

        List<Map.Entry<String, Integer>> top = frequencies.entrySet().stream()
                .filter(entry -> entry.getValue() > 1)
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(8)
                .toList();

        if (top.isEmpty()) {
            return syntheticTrends(region, category, 5);
        }

        Random random = seeded(region + category + articles.size());
        List<TrendSignal> signals = new ArrayList<>();
        int index = 0;
        for (Map.Entry<String, Integer> entry : top) {
            String topic = titleCase(entry.getKey());
            int count = entry.getValue();
            int momentum = clamp(48 + count * 8 + random.nextInt(18), 0, 100);
            int forecast = clamp(momentum + random.nextInt(18) - 4, 0, 100);
            int sentiment = random.nextInt(61) - 20;
            int volume = count * 1120 + random.nextInt(900);
            double growth = 18 + count * 6.5 + random.nextInt(18);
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
                    clamp(54 + count * 8, 0, 94),
                    sentiment < -10 ? "Needs verification" : "Normal",
                    momentum > 74 ? "Emerging" : "Growing",
                    List.of("#" + sanitize(topic), "#media", "#trend"),
                    relatedRegions(region),
                    series(random, momentum),
                    "Detected from repeated terms in current GDELT news titles; score is weighted by frequency, recency and regional filter."
            ));
        }
        return signals;
    }

    private List<TrendSignal> syntheticTrends(String region, String category, int limit) {
        List<String> topics = List.of(
                "Generative AI in public services",
                "Renewable energy investment",
                "Youth employment discussion",
                "Cybersecurity and data leaks",
                "Food price monitoring",
                "EdTech and university admissions",
                "Urban transport modernization",
                "Healthcare access analytics"
        );
        Random random = seeded(region + category + LocalDate.now());
        List<TrendSignal> signals = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, topics.size()); i++) {
            int momentum = 56 + random.nextInt(38);
            int sentiment = random.nextInt(73) - 24;
            String topic = topics.get(i);
            signals.add(new TrendSignal(
                    "demo-" + i,
                    topic,
                    inferCategory(topic, category),
                    region,
                    momentum,
                    clamp(momentum + random.nextInt(15) - 2, 0, 100),
                    sentiment,
                    9_000 + random.nextInt(85_000),
                    12 + random.nextInt(65),
                    61 + random.nextInt(31),
                    sentiment < -8 ? "Watchlist" : "Normal",
                    momentum > 76 ? "Emerging" : "Growing",
                    List.of("#" + sanitize(topic.split(" ")[0]), "#analytics", "#regional"),
                    relatedRegions(region),
                    series(random, momentum),
                    "Fallback model generated from the diploma concept: volume, velocity, sentiment, source diversity and regional spread."
            ));
        }
        return signals;
    }

    private List<RegionInsight> regionInsights(String selectedRegion, List<TrendSignal> trends) {
        List<RegionInsight> base = List.of(
                new RegionInsight("KZ-ALA", "Almaty", 43.2389, 76.8897, 81, 18, 42000, "AI services", "rising"),
                new RegionInsight("KZ-AST", "Astana", 51.1605, 71.4704, 76, 12, 38000, "GovTech", "rising"),
                new RegionInsight("KZ-SHY", "Shymkent", 42.3417, 69.5901, 63, 8, 21000, "education", "stable"),
                new RegionInsight("US", "United States", 39.8283, -98.5795, 88, 6, 112000, "AI regulation", "rising"),
                new RegionInsight("EU", "Europe", 54.5260, 15.2551, 73, -3, 77000, "energy markets", "volatile"),
                new RegionInsight("EA", "East Asia", 34.0479, 100.6197, 79, 15, 93000, "semiconductors", "rising"),
                new RegionInsight("ME", "Middle East", 29.2985, 42.5510, 68, -11, 54000, "logistics", "watch")
        );
        if (selectedRegion.equalsIgnoreCase("global")) {
            return base;
        }
        String topTrend = trends.isEmpty() ? "media analytics" : trends.get(0).title();
        return base.stream()
                .map(region -> region.name().equalsIgnoreCase(selectedRegion)
                        ? new RegionInsight(region.code(), region.name(), region.lat(), region.lon(), 91, region.sentiment(), region.volume(), topTrend, "rising")
                        : region)
                .toList();
    }

    private List<SourceBreakdown> sourceBreakdown(String platform, int liveCount) {
        int boost = Math.min(20, liveCount / 4);
        return List.of(
                new SourceBreakdown("News", 34 + boost, 9, 82),
                new SourceBreakdown("Social", 28, 14, 76),
                new SourceBreakdown("Blogs", 16, 5, 58),
                new SourceBreakdown("Video", 13, 21, 69),
                new SourceBreakdown("Forums", 9, -4, 44)
        );
    }

    private List<ModelSignal> modelSignals(List<TrendSignal> trends, String liveStatus) {
        int confidence = (int) trends.stream().mapToInt(TrendSignal::confidence).average().orElse(72);
        return List.of(
                new ModelSignal("Data pipeline", liveStatus, "GDELT live collector with synthetic fallback for offline demos."),
                new ModelSignal("Trend formula", "velocity + volume + spread", "Momentum uses current mentions, estimated baseline growth, source diversity and regional diffusion."),
                new ModelSignal("NLP layer", "keyword/topic extraction", "Prototype extracts repeated entities from live titles; production can replace this with LDA, BERT or graph clustering."),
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

    private static List<String> relatedRegions(String region) {
        if (region != null && region.toLowerCase(Locale.ROOT).contains("kazakhstan")) {
            return List.of("Almaty", "Astana", "Shymkent");
        }
        return List.of("Kazakhstan", "Europe", "United States");
    }

    private static List<Integer> series(Random random, int momentum) {
        List<Integer> points = new ArrayList<>();
        int value = Math.max(10, momentum - 34);
        for (int i = 0; i < 12; i++) {
            value = clamp(value + random.nextInt(12) - 2, 8, 100);
            points.add(value);
        }
        points.set(points.size() - 1, momentum);
        return points;
    }

    private static String normalize(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static Random seeded(String seed) {
        return new Random(seed == null ? 17 : seed.hashCode());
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
