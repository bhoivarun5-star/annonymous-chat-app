package com.privacychat.service;

public interface RealtimeNotifier {

    void sendToUser(String userId, String type, Object payload);

    void broadcastToChat(String chatId, String type, Object payload);
}
