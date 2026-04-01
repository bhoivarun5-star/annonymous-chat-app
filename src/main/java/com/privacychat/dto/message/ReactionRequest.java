package com.privacychat.dto.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ReactionRequest(
    @NotNull String chatId,
    @NotNull String messageId,
    @NotBlank String emoji
) {}
