package com.privacychat.dto.chat;

import java.time.Instant;

public record ChatRequestResponse(
    String id,
    String senderId,
    String senderUsername,
    String receiverId,
    String receiverUsername,
    String status,
    String chatId,
    String message,
    Instant createdAt
) {}
