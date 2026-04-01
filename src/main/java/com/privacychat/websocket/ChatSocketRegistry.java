package com.privacychat.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Component
public class ChatSocketRegistry {

    private final Map<String, Set<WebSocketSession>> sessionsByUser = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    public ChatSocketRegistry(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void register(String userId, WebSocketSession session) {
        sessionsByUser.computeIfAbsent(userId, key -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void unregister(String userId, WebSocketSession session) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                sessionsByUser.remove(userId);
            }
        }
    }

    public boolean isConnected(String userId) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        return sessions != null && sessions.stream().anyMatch(WebSocketSession::isOpen);
    }

    public void sendToUser(String userId, Object payload) {
        Set<WebSocketSession> sessions = sessionsByUser.getOrDefault(userId, Collections.emptySet());
        sendToSessions(sessions, payload);
    }

    public void sendToUsers(Set<String> userIds, Object payload) {
        for (String userId : userIds) {
            sendToUser(userId, payload);
        }
    }

    public Set<String> connectedUserIds() {
        return Collections.unmodifiableSet(sessionsByUser.keySet());
    }

    @PreDestroy
    public void closeAll() {
        sessionsByUser.values().forEach(this::closeSessions);
        sessionsByUser.clear();
    }

    private void sendToSessions(Set<WebSocketSession> sessions, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            TextMessage message = new TextMessage(json);
            for (WebSocketSession session : sessions) {
                if (session.isOpen()) {
                    session.sendMessage(message);
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to write websocket payload", ex);
        }
    }

    private void closeSessions(Set<WebSocketSession> sessions) {
        for (WebSocketSession session : sessions) {
            try {
                if (session.isOpen()) {
                    session.close();
                }
            } catch (IOException ignored) {
                // Best-effort shutdown.
            }
        }
    }
}
