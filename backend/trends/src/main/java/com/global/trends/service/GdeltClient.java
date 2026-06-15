package com.global.trends.service;

import com.global.trends.model.TrendModels.ArticleItem;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class GdeltClient {
    private static final String GDELT_DOC_API = "https://api.gdeltproject.org/api/v2/doc/doc";
    private static final String HN_SEARCH_API = "https://hn.algolia.com/api/v1/search_by_date";
    private static final DateTimeFormatter GDELT_DATE =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.ROOT).withZone(ZoneOffset.UTC);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build();
    private final ObjectMapper objectMapper;

    public GdeltClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<ArticleItem> search(String query, int maxRecords, String timespan) {
        try {
            URI uri = UriComponentsBuilder.fromUriString(GDELT_DOC_API)
                    .queryParam("query", query)
                    .queryParam("mode", "artlist")
                    .queryParam("format", "json")
                    .queryParam("sort", "datedesc")
                    .queryParam("maxrecords", Math.min(Math.max(maxRecords, 10), 100))
                    .queryParam("timespan", timespan)
                    .build()
                    .encode()
                    .toUri();

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(6))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300 || response.body().isBlank()) {
                return List.of();
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode articles = root.path("articles");
            if (!articles.isArray()) {
                return List.of();
            }

            List<ArticleItem> result = new ArrayList<>();
            for (JsonNode node : articles) {
                String title = text(node, "title");
                String url = text(node, "url");
                if (title.isBlank() || url.isBlank()) {
                    continue;
                }
                result.add(new ArticleItem(
                        title,
                        url,
                        text(node, "domain"),
                        firstPresent(node, "sourcecountry", "sourceCountry", "source_country"),
                        parseSeenDate(firstPresent(node, "seendate", "seenDate", "seen_at"))
                ));
            }
            return result;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    public List<ArticleItem> searchHackerNews(String query, int maxRecords) {
        List<ArticleItem> queried = searchHackerNewsOnce(query, maxRecords);
        if (!queried.isEmpty() || query == null || query.isBlank()) {
            return queried;
        }
        return searchHackerNewsOnce("", maxRecords);
    }

    private List<ArticleItem> searchHackerNewsOnce(String query, int maxRecords) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(HN_SEARCH_API)
                    .queryParam("tags", "story")
                    .queryParam("hitsPerPage", Math.min(Math.max(maxRecords, 10), 100));
            if (query != null && !query.isBlank()) {
                builder.queryParam("query", query.replaceAll("[()\"]", " "));
            }

            HttpRequest request = HttpRequest.newBuilder(builder.build().encode().toUri())
                    .timeout(Duration.ofSeconds(6))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300 || response.body().isBlank()) {
                return List.of();
            }

            JsonNode hits = objectMapper.readTree(response.body()).path("hits");
            if (!hits.isArray()) {
                return List.of();
            }

            List<ArticleItem> result = new ArrayList<>();
            for (JsonNode node : hits) {
                String title = firstPresent(node, "title", "story_title");
                if (title.isBlank()) {
                    continue;
                }
                String url = firstPresent(node, "url", "story_url");
                if (url.isBlank()) {
                    url = "https://news.ycombinator.com/item?id=" + text(node, "objectID");
                }
                result.add(new ArticleItem(
                        title,
                        url,
                        "news.ycombinator.com",
                        "Hacker News",
                        parseIsoDate(text(node, "created_at"))
                ));
            }
            return result;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private static String text(JsonNode node, String field) {
        return node.path(field).asText("");
    }

    private static String firstPresent(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = node.path(field).asText("");
            if (!value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private static Instant parseSeenDate(String value) {
        try {
            if (value == null || value.isBlank()) {
                return Instant.now();
            }
            return Instant.from(GDELT_DATE.parse(value.trim()));
        } catch (Exception ignored) {
            return Instant.now();
        }
    }

    private static Instant parseIsoDate(String value) {
        try {
            return value == null || value.isBlank() ? Instant.now() : Instant.parse(value);
        } catch (Exception ignored) {
            return Instant.now();
        }
    }
}
