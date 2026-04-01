package com.privacychat.dto.message;

import jakarta.validation.constraints.NotNull;

public record TypingEventRequest(
    @NotNull String chatId,
    boolean typing
) {}
