package com.privacychat.dto.call;

public record SignalRequest(
    String type,
    String chatId,
    String toUserId,
    String sdp,
    Object candidate
) {}
