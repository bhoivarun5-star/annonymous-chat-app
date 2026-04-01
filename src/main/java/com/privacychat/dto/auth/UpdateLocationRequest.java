package com.privacychat.dto.auth;

import jakarta.validation.constraints.NotNull;

public record UpdateLocationRequest(
    @NotNull Double latitude,
    @NotNull Double longitude,
    Boolean discoverable
) {}
