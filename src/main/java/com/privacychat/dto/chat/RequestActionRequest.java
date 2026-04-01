package com.privacychat.dto.chat;

import jakarta.validation.constraints.NotBlank;

public record RequestActionRequest(
    @NotBlank String requestId
) {}
