package com.civicfix.analytics.api;

import com.civicfix.analytics.domain.AnalyticsService;
import com.civicfix.analytics.domain.PublicTotals;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PublicTotalsController {

    private final AnalyticsService analytics;

    PublicTotalsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/api/v1/public/totals")
    PublicTotals totals() {
        return analytics.publicTotals();
    }
}
