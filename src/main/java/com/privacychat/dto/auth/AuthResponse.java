package com.privacychat.dto.auth;

public record AuthResponse(
    String message,
    String token,
    UserProfileResponse user
) {}
