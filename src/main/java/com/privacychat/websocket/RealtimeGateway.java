package com.privacychat.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.privacychat.dto.chat.SendChatRequest;
import com.privacychat.dto.message.ReactionRequest;
import com.privacychat.dto.message.SendMessageRequest;
import com.privacychat.dto.message.TypingEventRequest;
import com.privacychat.security.JwtService;
import com.privacychat.model.UserDoc;
import com.privacychat.repository.UserRepository;
import com.privacychat.service.ChatService;
import com.privacychat.service.MessageService;
import com.privacychat.service.PresenceService;
import com.privacychat.service.ReactionService;
import com.privacychat.service.RealtimeNotifier;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketSession;

@Service
public class RealtimeGateway implements RealtimeNotifier {

    private final ObjectMapper objectMapper;
    private final ChatSocketRegistry registry;
    private final JwtService jwtService;
    private final PresenceService presenceService;
    private final MessageService messageService;
    private final ReactionService reactionService;
    private final ChatService chatService;
    private final UserRepository userRepository;

    public RealtimeGateway(
        ObjectMapper objectMapper,
        ChatSocketRegistry registry,
        JwtService jwtService,
        PresenceService presenceService,
        MessageService messageService,
        ReactionService reactionService,
        ChatService chatService,
        UserRepository userRepository
    ) {
        this.objectMapper = objectMapper;
        this.registry = registry;
        this.jwtService = jwtService;
        this.presenceService = presenceService;
        this.messageService = messageService;
        this.reactionService = reactionService;
        this.chatService = chatService;
        this.userRepository = userRepository;
    }

    public void onConnect(WebSocketSession session) {
        // No-op until the client authenticates with an auth message.
    }

    public void onDisconnect(String userId, WebSocketSession session) {
        if (userId != null) {
            registry.unregister(userId, session);
            if (!registry.isConnected(userId)) {
                presenceService.markOffline(userId);
                broadcastToAll(event("presence.update", Map.of(
                    "userId", userId,
                    "online", false
                )));
            }
        }
    }

    public void handleMessage(WebSocketSession session, String rawJson) {
        try {
            JsonNode node = objectMapper.readTree(rawJson);
            String type = node.path("type").asText("");

            switch (type) {
                case "auth" -> authenticate(session, node);
                case "typing" -> forwardTyping(session, node);
                case "send.message" -> forwardMessage(session, node);
                case "message.read" -> forwardRead(session, node);
                case "reaction.add" -> forwardReaction(session, node);
                case "reaction.remove" -> forwardReactionRemoval(session, node);
                case "call.offer", "call.answer", "call.ice", "call.end" -> forwardCall(session, node, type);
                case "ping" -> sendRaw(session, event("pong", Map.of("timestamp", System.currentTimeMillis())));
                default -> sendRaw(session, event("error", Map.of("message", "Unsupported realtime event")));
            }
        } catch (Exception ex) {
            sendRaw(session, event("error", Map.of("message", ex.getMessage() == null ? "Realtime error" : ex.getMessage())));
        }
    }

    @Override
    public void sendToUser(String userId, String type, Object payload) {
        sendRawToUser(userId, event(type, payload));
    }

    @Override
    public void broadcastToChat(String chatId, String type, Object payload) {
        Set<String> participantIds = Set.copyOf(chatService.participantIds(chatId));
        sendToUsers(participantIds, event(type, payload));
    }

    private void authenticate(WebSocketSession session, JsonNode node) {
        String token = node.path("token").asText(null);
        if (token == null || token.isBlank()) {
            sendRaw(session, event("error", Map.of("message", "Missing token")));
            return;
        }
        if (!jwtService.isValid(token)) {
            sendRaw(session, event("error", Map.of("message", "Invalid token")));
            return;
        }
        String userId = jwtService.extractUserId(token).orElse(null);
        if (userId == null) {
            sendRaw(session, event("error", Map.of("message", "Invalid token")));
            return;
        }
        session.getAttributes().put("userId", userId);
        registry.register(userId, session);
        presenceService.markOnline(userId);
        sendRaw(session, event("auth.ok", Map.of("userId", userId)));
        broadcastToAll(event("presence.update", Map.of("userId", userId, "online", true)));
    }

    private void forwardTyping(WebSocketSession session, JsonNode node) {
        String userId = sessionUserId(session);
        String chatId = node.path("chatId").asText("");
        boolean typing = node.path("typing").asBoolean(false);
        if (userId == null || chatId.isBlank()) {
            return;
        }
        chatService.requireParticipant(userId, chatId);
        broadcastToChat(chatId, "chat.typing", Map.of(
            "chatId", chatId,
            "userId", userId,
            "typing", typing
        ));
    }

    private void forwardMessage(WebSocketSession session, JsonNode node) {
        String userId = sessionUserId(session);
        if (userId == null) {
            sendRaw(session, event("error", Map.of("message", "Authenticate first")));
            return;
        }
        String chatId = node.path("chatId").asText("");
        String content = node.path("content").asText("");
        String fileUrl = node.path("fileUrl").asText(null);
        String fileName = node.path("fileName").asText(null);
        String mimeType = node.path("mimeType").asText(null);
        String replyToMessageId = node.path("replyToMessageId").asText(null);
        SendMessageRequest request = new SendMessageRequest(chatId, content, fileUrl, fileName, mimeType, replyToMessageId);
        var message = messageService.sendMessage(userId, request);
        broadcastToChat(chatId, "chat.message", message);

        for (String participantId : chatService.participantIds(chatId)) {
            if (!participantId.equals(userId) && isOnline(participantId)) {
                messageService.markDelivered(participantId, chatId, message.id());
            }
        }
    }

    private void forwardRead(WebSocketSession session, JsonNode node) {
        String userId = sessionUserId(session);
        String chatId = node.path("chatId").asText("");
        String messageId = node.path("messageId").asText("");
        if (userId == null || chatId.isBlank() || messageId.isBlank()) {
            return;
        }
        messageService.markChatRead(userId, chatId, messageId);
        broadcastToChat(chatId, "chat.read", Map.of(
            "chatId", chatId,
            "messageId", messageId,
            "userId", userId
        ));
    }

    private void forwardReaction(WebSocketSession session, JsonNode node) {
        String userId = sessionUserId(session);
        String chatId = node.path("chatId").asText("");
        String messageId = node.path("messageId").asText("");
        String emoji = node.path("emoji").asText("");
        if (userId == null || chatId.isBlank() || messageId.isBlank()) {
            return;
        }
        List<String> reactions = reactionService.react(userId, chatId, messageId, emoji);
        broadcastToChat(chatId, "chat.reaction", Map.of(
            "chatId", chatId,
            "messageId", messageId,
            "reactions", reactions
        ));
    }

    private void forwardReactionRemoval(WebSocketSession session, JsonNode node) {
        String userId = sessionUserId(session);
        String chatId = node.path("chatId").asText("");
        String messageId = node.path("messageId").asText("");
        if (userId == null || chatId.isBlank() || messageId.isBlank()) {
            return;
        }
        reactionService.removeReaction(userId, chatId, messageId);
        broadcastToChat(chatId, "chat.reaction", Map.of(
            "chatId", chatId,
            "messageId", messageId,
            "reactions", reactionService.groupedReactions(chatId, messageId)
        ));
    }

    private void forwardCall(WebSocketSession session, JsonNode node, String type) {
        String userId = sessionUserId(session);
        String toUserId = node.path("toUserId").asText("");
        String chatId = node.path("chatId").asText("");
        if (userId == null || toUserId.isBlank()) {
            return;
        }
        java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("type", type);
        payload.put("fromUserId", userId);
        payload.put("chatId", chatId);
        payload.put("sdp", node.path("sdp").isMissingNode() ? null : node.path("sdp").asText(null));
        payload.put("candidate", node.path("candidate").isMissingNode() ? null : node.path("candidate"));
        sendToUser(toUserId, "call.signal", payload);
    }

    private void sendRawToUser(String userId, Object payload) {
        registry.sendToUser(userId, payload);
    }

    private void sendToUsers(Set<String> userIds, Object payload) {
        registry.sendToUsers(userIds, payload);
    }

    private void sendRaw(WebSocketSession session, Object payload) {
        try {
            session.sendMessage(new org.springframework.web.socket.TextMessage(objectMapper.writeValueAsString(payload)));
        } catch (Exception ignored) {
        }
    }

    private void broadcastToAll(Object payload) {
        for (String userId : registry.connectedUserIds()) {
            sendRawToUser(userId, payload);
        }
    }

    private boolean isOnline(String userId) {
        return userRepository.findById(userId).map(UserDoc::getOnline).orElse(false);
    }

    private String sessionUserId(WebSocketSession session) {
        Object value = session.getAttributes().get("userId");
        return value == null ? null : value.toString();
    }

    private Object event(String type, Object data) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("type", type);
        node.set("data", objectMapper.valueToTree(data));
        return node;
    }
}
