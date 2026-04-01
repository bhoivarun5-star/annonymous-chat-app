package com.privacychat.dto.moderation;

import jakarta.validation.constraints.NotBlank;

public record ReportRequest(
    @NotBlank String targetId,
    @NotBlank String reason
) {}
