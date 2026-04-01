package com.privacychat.dto.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SendChatRequest(
    @NotNull String receiverId,
    @NotBlank String message
) {}
