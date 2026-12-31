package com.civicfix.verification.domain;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** How long reporters have to answer before the issue closes as not verified. */
@ConfigurationProperties("civicfix.verification")
public record VerificationProperties(Duration window) {}
