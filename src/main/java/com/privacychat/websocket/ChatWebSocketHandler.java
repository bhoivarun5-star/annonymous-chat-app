package com.privacychat.websocket;

import java.io.IOException;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

public class ChatWebSocketHandler extends TextWebSocketHandler {

    private final RealtimeGateway realtimeGateway;

    public ChatWebSocketHandler(RealtimeGateway realtimeGateway) {
        this.realtimeGateway = realtimeGateway;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        realtimeGateway.onConnect(session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        realtimeGateway.handleMessage(session, message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String userId = session.getAttributes().get("userId") == null
            ? null
            : session.getAttributes().get("userId").toString();
        realtimeGateway.onDisconnect(userId, session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        if (session.isOpen()) {
            try {
                session.close(CloseStatus.SERVER_ERROR);
            } catch (IOException ignored) {
                // Ignore transport cleanup failures.
            }
        }
        super.handleTransportError(session, exception);
    }
}
