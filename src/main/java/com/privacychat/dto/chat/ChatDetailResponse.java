package com.privacychat.dto.chat;

import java.time.Instant;
import java.util.List;

public record ChatDetailResponse(
    String id,
    String title,
    String type,
    List<String> participantIds,
    List<String> participantUsernames,
    Instant lastActivityAt
) {}
