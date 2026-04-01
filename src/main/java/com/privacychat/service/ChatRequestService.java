package com.privacychat.service;

import com.privacychat.dto.chat.ChatDetailResponse;
import com.privacychat.dto.chat.ChatRequestResponse;
import com.privacychat.exception.ApiException;
import com.privacychat.model.ChatDoc;
import com.privacychat.model.ChatRequestDoc;
import com.privacychat.model.ChatRequestStatus;
import com.privacychat.model.UserDoc;
import com.privacychat.repository.ActivityRepository;
import com.privacychat.repository.ChatRepository;
import com.privacychat.repository.ChatRequestRepository;
import com.privacychat.repository.ModerationRepository;
import com.privacychat.repository.UserRepository;
import com.privacychat.util.AppUtils;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ChatRequestService {

    private final ChatRequestRepository chatRequestRepository;
    private final ChatRepository chatRepository;
    private final UserRepository userRepository;
    private final ModerationRepository moderationRepository;
    private final ActivityRepository activityRepository;
    private final ChatService chatService;
    private final RealtimeNotifier realtimeNotifier;

    public ChatRequestService(
        ChatRequestRepository chatRequestRepository,
        ChatRepository chatRepository,
        UserRepository userRepository,
        ModerationRepository moderationRepository,
        ActivityRepository activityRepository,
        ChatService chatService,
        RealtimeNotifier realtimeNotifier
    ) {
        this.chatRequestRepository = chatRequestRepository;
        this.chatRepository = chatRepository;
        this.userRepository = userRepository;
        this.moderationRepository = moderationRepository;
        this.activityRepository = activityRepository;
        this.chatService = chatService;
        this.realtimeNotifier = realtimeNotifier;
    }

    public ChatRequestResponse sendRequest(String senderId, String receiverId, String introMessage) {
        if (senderId.equals(receiverId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot send a request to yourself");
        }

        UserDoc sender = requireUser(senderId);
        UserDoc receiver = requireUser(receiverId);
        ensureNotBlocked(senderId, receiverId);

        String pairKey = AppUtils.pairKey(senderId, receiverId);
        if (chatRepository.findDirectByPairKey(pairKey).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "A chat already exists between these users");
        }
        if (chatRequestRepository.findPendingByPairKey(pairKey).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "A pending request already exists");
        }

        ChatRequestDoc request = ChatRequestDoc.builder()
            .id(UUID.randomUUID().toString())
            .pairKey(pairKey)
            .senderId(senderId)
            .senderUsername(sender.getUsername())
            .receiverId(receiverId)
            .receiverUsername(receiver.getUsername())
            .status(ChatRequestStatus.PENDING)
            .message(introMessage == null ? null : introMessage.trim())
            .createdAt(new Date())
            .updatedAt(new Date())
            .build();
        chatRequestRepository.create(request);
        activityRepository.log("CHAT_REQUEST", senderId, receiverId, null, "chat request sent");

        realtimeNotifier.sendToUser(receiverId, "chat.request.received", toResponse(request));
        return toResponse(request);
    }

    public List<ChatRequestResponse> listIncoming(String receiverId) {
        return chatRequestRepository.listIncoming(receiverId).stream()
            .map(this::toResponse)
            .toList();
    }

    public List<ChatRequestResponse> listOutgoing(String senderId) {
        return chatRequestRepository.listOutgoing(senderId).stream()
            .map(this::toResponse)
            .toList();
    }

    public ChatDetailResponse acceptRequest(String receiverId, String requestId) {
        ChatRequestDoc request = chatRequestRepository.findById(requestId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Request not found"));
        if (!receiverId.equals(request.getReceiverId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot accept this request");
        }
        if (request.getStatus() != ChatRequestStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Request already processed");
        }

        ChatDoc chat = chatService.createDirectChat(request.getSenderId(), request.getReceiverId());
        chatRequestRepository.updateStatus(requestId, ChatRequestStatus.ACCEPTED, chat.getId());
        activityRepository.log("CHAT_REQUEST_ACCEPTED", receiverId, request.getSenderId(), chat.getId(), "chat request accepted");
        realtimeNotifier.sendToUser(
            request.getSenderId(),
            "chat.request.accepted",
            new ChatRequestResponse(
                request.getId(),
                request.getSenderId(),
                request.getSenderUsername(),
                request.getReceiverId(),
                request.getReceiverUsername(),
                ChatRequestStatus.ACCEPTED.name().toLowerCase(Locale.ROOT),
                chat.getId(),
                request.getMessage(),
                AppUtils.toInstant(request.getCreatedAt())
            )
        );
        return chatService.getChatDetail(receiverId, chat.getId());
    }

    public ChatRequestResponse rejectRequest(String receiverId, String requestId) {
        ChatRequestDoc request = chatRequestRepository.findById(requestId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Request not found"));
        if (!receiverId.equals(request.getReceiverId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot reject this request");
        }
        if (request.getStatus() != ChatRequestStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Request already processed");
        }

        chatRequestRepository.updateStatus(requestId, ChatRequestStatus.REJECTED, request.getChatId());
        activityRepository.log("CHAT_REQUEST_REJECTED", receiverId, request.getSenderId(), null, "chat request rejected");
        realtimeNotifier.sendToUser(
            request.getSenderId(),
            "chat.request.rejected",
            toResponse(request)
        );
        request.setStatus(ChatRequestStatus.REJECTED);
        request.setUpdatedAt(new Date());
        return toResponse(request);
    }

    private void ensureNotBlocked(String senderId, String receiverId) {
        if (moderationRepository.isBlockedEitherWay(senderId, receiverId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This user cannot receive your request");
        }
    }

    private UserDoc requireUser(String userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private ChatRequestResponse toResponse(ChatRequestDoc request) {
        return new ChatRequestResponse(
            request.getId(),
            request.getSenderId(),
            request.getSenderUsername(),
            request.getReceiverId(),
            request.getReceiverUsername(),
            request.getStatus().name().toLowerCase(Locale.ROOT),
            request.getChatId(),
            request.getMessage(),
            AppUtils.toInstant(request.getCreatedAt())
        );
    }
}
