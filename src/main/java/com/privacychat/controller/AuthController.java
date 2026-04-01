package com.privacychat.controller;

import com.privacychat.dto.auth.AuthResponse;
import com.privacychat.dto.auth.LoginRequest;
import com.privacychat.dto.auth.RegisterRequest;
import com.privacychat.dto.auth.UpdateLocationRequest;
import com.privacychat.dto.auth.UpdateProfileRequest;
import com.privacychat.dto.auth.UserProfileResponse;
import com.privacychat.service.AuthService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.privacychat.controller.ControllerAuthSupport.requireUserId;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> me(Principal principal) {
        return ResponseEntity.ok(authService.me(requireUserId(principal)));
    }

    @PutMapping("/profile")
    public ResponseEntity<UserProfileResponse> updateProfile(
        Principal principal,
        @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(authService.updateProfile(requireUserId(principal), request));
    }

    @PutMapping("/location")
    public ResponseEntity<UserProfileResponse> updateLocation(
        Principal principal,
        @Valid @RequestBody UpdateLocationRequest request
    ) {
        return ResponseEntity.ok(authService.updateLocation(requireUserId(principal), request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(Principal principal) {
        authService.setOffline(requireUserId(principal));
        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }
}
