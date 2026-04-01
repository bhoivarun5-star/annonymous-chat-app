package com.privacychat.dto.message;

import java.time.Instant;
import java.util.List;

public record MessageResponse(
    String id,
    String chatId,
    String senderId,
    String senderUsername,
    String content,
    String status,
    String type,
    String fileUrl,
    String fileName,
    String mimeType,
    Instant sentAt,
    Instant deliveredAt,
    Instant readAt,
    String replyToMessageId,
    String replyToSenderId,
    String replyToSenderUsername,
    String replyToContent,
    Instant replyToSentAt,
    List<String> reactions
) {}
