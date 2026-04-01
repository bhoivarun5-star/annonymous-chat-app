package com.privacychat.service;

import com.privacychat.dto.app.AppBootstrapResponse;
import com.privacychat.dto.chat.ChatRequestResponse;
import com.privacychat.dto.chat.ChatSummaryResponse;
import com.privacychat.dto.nearby.NearbyUserResponse;
import com.privacychat.exception.ApiException;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AppBootstrapService {

    private final AuthService authService;
    private final ChatService chatService;
    private final ChatRequestService chatRequestService;
    private final NearbyService nearbyService;

    public AppBootstrapService(
        AuthService authService,
        ChatService chatService,
        ChatRequestService chatRequestService,
        NearbyService nearbyService
    ) {
        this.authService = authService;
        this.chatService = chatService;
        this.chatRequestService = chatRequestService;
        this.nearbyService = nearbyService;
    }

    public AppBootstrapResponse bootstrap(String userId, Double radiusKm) {
        var user = authService.me(userId);
        List<ChatSummaryResponse> chats = chatService.listChats(userId);
        List<ChatRequestResponse> incomingRequests = chatRequestService.listIncoming(userId);
        List<ChatRequestResponse> outgoingRequests = chatRequestService.listOutgoing(userId);
        NearbySnapshot nearby = safeNearby(userId, radiusKm);

        long unreadMessageCount = chats.stream()
            .mapToLong(chat -> chat.unreadCount() == null ? 0L : chat.unreadCount())
            .sum();

        return new AppBootstrapResponse(
            user,
            chats,
            nearby.users(),
            nearby.error(),
            incomingRequests,
            outgoingRequests,
            unreadMessageCount,
            incomingRequests.size(),
            Instant.now()
        );
    }

    private NearbySnapshot safeNearby(String userId, Double radiusKm) {
        try {
            return new NearbySnapshot(nearbyService.findNearby(userId, radiusKm), "");
        } catch (ApiException ex) {
            if (ex.getStatus() == HttpStatus.BAD_REQUEST && ex.getMessage() != null && ex.getMessage().toLowerCase().contains("location")) {
                return new NearbySnapshot(List.of(), ex.getMessage());
            }
            throw ex;
        }
    }

    private record NearbySnapshot(List<NearbyUserResponse> users, String error) {}
}
