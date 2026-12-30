package com.civicfix.media.domain;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("civicfix.media")
public record MediaProperties(Path directory, String orphanCleanupCron) {}
