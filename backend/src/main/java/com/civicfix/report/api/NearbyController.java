package com.civicfix.report.api;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.security.CurrentUser;
import com.civicfix.report.domain.NearbyIssue;
import com.civicfix.report.domain.NearbyIssues;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Under /issues in the API, but in this module because suggesting duplicates is part of reporting. */
@RestController
@RequestMapping("/api/v1/issues/nearby")
class NearbyController {

    private final NearbyIssues nearby;

    NearbyController(NearbyIssues nearby) {
        this.nearby = nearby;
    }

    @GetMapping
    List<NearbyIssue> nearby(
            @RequestParam double lat,
            @RequestParam double lng,
            @RequestParam long categoryId,
            @AuthenticationPrincipal Jwt jwt) {
        if (!(lat >= -90 && lat <= 90)) {
            throw new InvalidFieldException("lat", "This is not a valid latitude.");
        }
        if (!(lng >= -180 && lng <= 180)) {
            throw new InvalidFieldException("lng", "This is not a valid longitude.");
        }
        return nearby.find(categoryId, lat, lng, CurrentUser.id(jwt));
    }
}
