package com.privacychat.config;

import com.privacychat.websocket.ChatWebSocketHandler;
import com.privacychat.websocket.RealtimeGateway;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final RealtimeGateway realtimeGateway;

    public WebSocketConfig(RealtimeGateway realtimeGateway) {
        this.realtimeGateway = realtimeGateway;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new ChatWebSocketHandler(realtimeGateway), "/ws")
            .setAllowedOriginPatterns("*");
    }
}
