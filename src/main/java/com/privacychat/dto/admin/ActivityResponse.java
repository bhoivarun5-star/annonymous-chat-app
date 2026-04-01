package com.privacychat.dto.admin;

import java.time.Instant;

public record ActivityResponse(
    String id,
    String type,
    String actorId,
    String targetId,
    String chatId,
    String summary,
    Instant createdAt
) {}
