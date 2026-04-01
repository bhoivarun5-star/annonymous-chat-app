package com.privacychat.dto.app;

import com.privacychat.dto.auth.UserProfileResponse;
import com.privacychat.dto.chat.ChatRequestResponse;
import com.privacychat.dto.chat.ChatSummaryResponse;
import com.privacychat.dto.nearby.NearbyUserResponse;
import java.time.Instant;
import java.util.List;

public record AppBootstrapResponse(
    UserProfileResponse user,
    List<ChatSummaryResponse> chats,
    List<NearbyUserResponse> nearbyUsers,
    String nearbyError,
    List<ChatRequestResponse> incomingRequests,
    List<ChatRequestResponse> outgoingRequests,
    long unreadMessageCount,
    long pendingRequestCount,
    Instant serverTime
) {}
