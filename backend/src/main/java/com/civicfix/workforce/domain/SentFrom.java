package com.civicfix.workforce.domain;

/** Where the browser says the worker was when adding the photos. It is measured and then forgotten. */
public record SentFrom(double latitude, double longitude, double accuracyM) {}
