package com.privacychat.dto.chat;

import java.time.Instant;
import java.util.List;

public record ChatSummaryResponse(
    String id,
    String title,
    String type,
    List<String> participantUsernames,
    String lastMessagePreview,
    Instant lastActivityAt,
    Long unreadCount
) {}
