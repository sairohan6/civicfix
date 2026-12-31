package com.civicfix.analytics.api;

import com.civicfix.analytics.domain.AnalyticsService;
import com.civicfix.analytics.domain.Summary;
import com.civicfix.common.security.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analytics")
class AnalyticsController {

    private final AnalyticsService analytics;

    AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/summary")
    Summary summary(@AuthenticationPrincipal Jwt jwt) {
        return analytics.summary(CurrentUser.id(jwt));
    }
}
