package com.privacychat.dto.message;

import jakarta.validation.constraints.NotNull;

public record SendMessageRequest(
    @NotNull String chatId,
    String content,
    String fileUrl,
    String fileName,
    String mimeType,
    String replyToMessageId
) {}
