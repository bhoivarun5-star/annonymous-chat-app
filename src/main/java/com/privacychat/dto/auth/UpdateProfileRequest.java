package com.privacychat.dto.auth;

import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
    @Size(min = 3, max = 32) String username,
    String bio,
    String avatarUrl,
    Boolean discoverable
) {}
