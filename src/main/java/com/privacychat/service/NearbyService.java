package com.privacychat.service;

import com.privacychat.config.AppProperties;
import com.privacychat.dto.nearby.NearbyUserResponse;
import com.privacychat.exception.ApiException;
import com.privacychat.model.ChatDoc;
import com.privacychat.model.ChatRequestDoc;
import com.privacychat.model.UserDoc;
import com.privacychat.repository.ChatRepository;
import com.privacychat.repository.ChatRequestRepository;
import com.privacychat.repository.ModerationRepository;
import com.privacychat.repository.UserRepository;
import com.privacychat.util.AppUtils;
import com.privacychat.util.GeoUtils;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class NearbyService {

    private final UserRepository userRepository;
    private final ModerationRepository moderationRepository;
    private final ChatRepository chatRepository;
    private final ChatRequestRepository chatRequestRepository;
    private final AppProperties properties;

    public NearbyService(
        UserRepository userRepository,
        ModerationRepository moderationRepository,
        ChatRepository chatRepository,
        ChatRequestRepository chatRequestRepository,
        AppProperties properties
    ) {
        this.userRepository = userRepository;
        this.moderationRepository = moderationRepository;
        this.chatRepository = chatRepository;
        this.chatRequestRepository = chatRequestRepository;
        this.properties = properties;
    }

    public List<NearbyUserResponse> findNearby(String userId, Double radiusKm) {
        UserDoc current = userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));

        if (current.getLatitude() == null || current.getLongitude() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Set your location before discovering nearby users");
        }

        double radius = radiusKm != null && radiusKm > 0 ? radiusKm : properties.publicRadiusKm();

        return userRepository.listDiscoverableUsers(userId).stream()
            .filter(candidate -> candidate.getLatitude() != null && candidate.getLongitude() != null)
            .filter(candidate -> !moderationRepository.isBlockedEitherWay(userId, candidate.getId()))
            .map(candidate -> toNearbyUser(current, candidate))
            .filter(item -> item.distanceValue() <= radius)
            .sorted(Comparator.comparingDouble(NearbyDistance::distanceValue))
            .limit(properties.maxNearbyResults())
            .map(item -> new NearbyUserResponse(
                item.user().getId(),
                item.user().getUsername(),
                AppUtils.distanceLabel(item.distanceValue()),
                item.user().getOnline(),
                AppUtils.toInstant(item.user().getLastSeenAt()),
                item.relationshipStatus(),
                item.directChatId(),
                item.requestId()
            ))
            .toList();
    }

    private NearbyDistance toNearbyUser(UserDoc current, UserDoc candidate) {
        double distance = GeoUtils.haversineKm(
            current.getLatitude(),
            current.getLongitude(),
            candidate.getLatitude(),
            candidate.getLongitude()
        );
        String pairKey = AppUtils.pairKey(current.getId(), candidate.getId());
        ChatDoc directChat = chatRepository.findDirectByPairKey(pairKey).orElse(null);
        if (directChat != null) {
            return new NearbyDistance(candidate, AppUtils.roundToTenth(distance), "connected", directChat.getId(), null);
        }

        ChatRequestDoc pending = chatRequestRepository.findPendingByPairKey(pairKey).orElse(null);
        if (pending != null) {
            String relationshipStatus = current.getId().equals(pending.getSenderId())
                ? "pending_outgoing"
                : "pending_incoming";
            return new NearbyDistance(candidate, AppUtils.roundToTenth(distance), relationshipStatus, null, pending.getId());
        }

        return new NearbyDistance(candidate, AppUtils.roundToTenth(distance), "available", null, null);
    }

    private record NearbyDistance(UserDoc user, double distanceValue, String relationshipStatus, String directChatId, String requestId) {}
}
