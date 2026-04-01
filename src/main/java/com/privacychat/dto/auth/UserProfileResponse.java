package com.privacychat.dto.auth;

import java.time.Instant;

public record UserProfileResponse(
    String id,
    String username,
    String email,
    String bio,
    String avatarUrl,
    Boolean discoverable,
    Boolean online,
    Double latitude,
    Double longitude,
    Instant locationUpdatedAt,
    Instant lastSeenAt,
    String role
) {}
