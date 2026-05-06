package com.global.trends.api;

import com.global.trends.model.TrendModels.AlertsResponse;
import com.global.trends.model.TrendModels.DashboardResponse;
import com.global.trends.model.TrendModels.ForecastResponse;
import com.global.trends.model.TrendModels.HistoryResponse;
import com.global.trends.model.TrendModels.LiveTrendResponse;
import com.global.trends.model.TrendModels.RegionResponse;
import com.global.trends.model.TrendModels.SourcesResponse;
import com.global.trends.service.TrendAnalyticsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/trends")
public class TrendController {
    private final TrendAnalyticsService trendAnalyticsService;

    public TrendController(TrendAnalyticsService trendAnalyticsService) {
        this.trendAnalyticsService = trendAnalyticsService;
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard(
            @RequestParam(defaultValue = "Global") String region,
            @RequestParam(defaultValue = "all") String category,
            @RequestParam(defaultValue = "24h") String window,
            @RequestParam(defaultValue = "all") String platform
    ) {
        return trendAnalyticsService.dashboard(region, category, window, platform);
    }

    @GetMapping("/live")
    public LiveTrendResponse live(
            @RequestParam(defaultValue = "Global") String region,
            @RequestParam(defaultValue = "all") String category
    ) {
        return trendAnalyticsService.liveTrends(region, category);
    }

    @GetMapping("/regions")
    public RegionResponse regions(
            @RequestParam(defaultValue = "Global") String region,
            @RequestParam(defaultValue = "all") String category
    ) {
        return trendAnalyticsService.regions(region, category);
    }

    @GetMapping("/forecast")
    public ForecastResponse forecast(
            @RequestParam(defaultValue = "Global") String region,
            @RequestParam(defaultValue = "all") String category
    ) {
        return trendAnalyticsService.forecast(region, category);
    }

    @GetMapping("/history")
    public HistoryResponse history() {
        return trendAnalyticsService.history();
    }

    @GetMapping("/alerts")
    public AlertsResponse alerts(
            @RequestParam(defaultValue = "Global") String region,
            @RequestParam(defaultValue = "all") String category
    ) {
        return trendAnalyticsService.alerts(region, category);
    }

    @GetMapping("/sources")
    public SourcesResponse sources(
            @RequestParam(defaultValue = "Global") String region,
            @RequestParam(defaultValue = "all") String category,
            @RequestParam(defaultValue = "all") String platform
    ) {
        return trendAnalyticsService.sources(region, category, platform);
    }
}
