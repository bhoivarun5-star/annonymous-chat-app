package com.privacychat.controller;

import com.privacychat.exception.ApiException;
import java.security.Principal;
import org.springframework.http.HttpStatus;

final class ControllerAuthSupport {

    private ControllerAuthSupport() {
    }

    static String requireUserId(Principal principal) {
        if (principal == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }

        String userId = principal.getName();
        if (userId == null || userId.isBlank() || "anonymousUser".equals(userId)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }

        return userId;
    }
}
