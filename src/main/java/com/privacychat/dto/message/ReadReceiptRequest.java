package com.privacychat.dto.message;

import jakarta.validation.constraints.NotNull;

public record ReadReceiptRequest(
    @NotNull String chatId,
    @NotNull String messageId
) {}
