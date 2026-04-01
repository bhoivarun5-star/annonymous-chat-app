package com.privacychat.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Jwt jwt,
    Encryption encryption,
    Firebase firebase,
    String uploadDir,
    long cleanupHours,
    double publicRadiusKm,
    int maxNearbyResults
) {
    public record Jwt(String secret, long expirationMs) {}

    public record Encryption(String secret) {}

    public record Firebase(String projectId, String credentialsPath, String credentialsJson) {}
}
