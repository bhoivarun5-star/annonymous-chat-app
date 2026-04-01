package com.privacychat.dto.moderation;

import jakarta.validation.constraints.NotBlank;

public record BlockRequest(@NotBlank String targetId) {}
