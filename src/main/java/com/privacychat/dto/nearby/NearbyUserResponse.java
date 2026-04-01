package com.privacychat.dto.nearby;

import java.time.Instant;

public record NearbyUserResponse(
    String id,
    String username,
    String distanceLabel,
    Boolean online,
    Instant lastSeenAt,
    String relationshipStatus,
    String directChatId,
    String requestId
) {}
