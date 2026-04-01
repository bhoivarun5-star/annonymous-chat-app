package com.privacychat.dto.admin;

public record AdminStatsResponse(
    long totalUsers,
    long onlineUsers,
    long totalChats,
    long totalMessages,
    long pendingRequests
) {}
