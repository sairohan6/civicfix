package com.civicfix.report.domain;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("civicfix.reports")
public record ReportProperties(int maxPerHour) {}
