package com.privacychat.service;

import com.privacychat.dto.auth.AuthResponse;
import com.privacychat.dto.auth.LoginRequest;
import com.privacychat.dto.auth.RegisterRequest;
import com.privacychat.dto.auth.UpdateLocationRequest;
import com.privacychat.dto.auth.UpdateProfileRequest;
import com.privacychat.dto.auth.UserProfileResponse;
import com.privacychat.exception.ApiException;
import com.privacychat.model.PresenceState;
import com.privacychat.model.UserDoc;
import com.privacychat.model.UserRole;
import com.privacychat.repository.UserRepository;
import com.privacychat.security.JwtService;
import com.privacychat.util.AppUtils;
import java.util.Date;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String username = normalizeUsername(request.username());

        if (userRepository.findByEmail(email).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        }
        if (userRepository.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already taken");
        }

        UserDoc user = UserDoc.builder()
            .id(UUID.randomUUID().toString())
            .username(username)
            .email(email)
            .passwordHash(passwordEncoder.encode(request.password()))
            .role(UserRole.USER)
            .discoverable(Boolean.TRUE.equals(request.discoverable()))
            .online(false)
            .presenceState(PresenceState.OFFLINE)
            .latitude(request.latitude())
            .longitude(request.longitude())
            .locationUpdatedAt(request.latitude() != null && request.longitude() != null ? new Date() : null)
            .lastSeenAt(new Date())
            .bio("")
            .avatarUrl("")
            .createdAt(new Date())
            .updatedAt(new Date())
            .build();

        userRepository.save(user);
        return new AuthResponse("Registration successful", jwtService.generateToken(user), toProfile(user));
    }

    public AuthResponse login(LoginRequest request) {
        String identifier = normalizeIdentifier(request.identifier());
        UserDoc user = userRepository.findByEmail(identifier)
            .or(() -> userRepository.findByUsername(identifier))
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        user.setOnline(true);
        user.setPresenceState(PresenceState.ONLINE);
        user.setLastSeenAt(new Date());
        user.setUpdatedAt(new Date());
        userRepository.save(user);
        return new AuthResponse("Login successful", jwtService.generateToken(user), toProfile(user));
    }

    public UserProfileResponse me(String userId) {
        return toProfile(requireUser(userId));
    }

    public UserProfileResponse updateProfile(String userId, UpdateProfileRequest request) {
        UserDoc user = requireUser(userId);
        if (AppUtils.hasText(request.username())) {
            String normalized = normalizeUsername(request.username());
            if (!normalized.equals(user.getUsername()) && userRepository.existsByUsername(normalized)) {
                throw new ApiException(HttpStatus.CONFLICT, "Username already taken");
            }
            user.setUsername(normalized);
        }
        if (request.discoverable() != null) {
            user.setDiscoverable(request.discoverable());
        }
        if (request.bio() != null) {
            user.setBio(request.bio().trim());
        }
        if (request.avatarUrl() != null) {
            user.setAvatarUrl(request.avatarUrl().trim());
        }
        user.setUpdatedAt(new Date());
        userRepository.save(user);
        return toProfile(user);
    }

    public UserProfileResponse updateLocation(String userId, UpdateLocationRequest request) {
        validateCoordinates(request.latitude(), request.longitude());
        UserDoc user = requireUser(userId);
        user.setLatitude(request.latitude());
        user.setLongitude(request.longitude());
        user.setLocationUpdatedAt(new Date());
        if (request.discoverable() != null) {
            user.setDiscoverable(request.discoverable());
        }
        user.setUpdatedAt(new Date());
        userRepository.save(user);
        return toProfile(user);
    }

    public void setOffline(String userId) {
        userRepository.findById(userId).ifPresent(user -> {
            user.setOnline(false);
            user.setPresenceState(PresenceState.OFFLINE);
            user.setLastSeenAt(new Date());
            user.setUpdatedAt(new Date());
            userRepository.save(user);
        });
    }

    public UserDoc requireUser(String userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    public Optional<UserDoc> findUserById(String userId) {
        return userRepository.findById(userId);
    }

    private String normalizeEmail(String email) {
        if (!AppUtils.hasText(email)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email is required");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeUsername(String username) {
        if (!AppUtils.hasText(username)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Username is required");
        }
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeIdentifier(String identifier) {
        if (!AppUtils.hasText(identifier)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Identifier is required");
        }
        return identifier.trim().toLowerCase(Locale.ROOT);
    }

    private void validateCoordinates(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Latitude and longitude are required");
        }
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid coordinates");
        }
    }

    private UserProfileResponse toProfile(UserDoc user) {
        return new UserProfileResponse(
            user.getId(),
            user.getUsername(),
            user.getEmail(),
            user.getBio(),
            user.getAvatarUrl(),
            user.getDiscoverable(),
            user.getOnline(),
            user.getLatitude(),
            user.getLongitude(),
            AppUtils.toInstant(user.getLocationUpdatedAt()),
            AppUtils.toInstant(user.getLastSeenAt()),
            user.getRole() != null ? user.getRole().name().toLowerCase(Locale.ROOT) : "user"
        );
    }
}
