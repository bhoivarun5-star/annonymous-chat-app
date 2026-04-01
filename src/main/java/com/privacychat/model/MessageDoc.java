package com.privacychat.model;

import java.util.Date;
import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageDoc {
    private String id;
    private String chatId;
    private String senderId;
    private String senderUsername;
    private MessageType type;
    private MessageStatus status;
    private String encryptedContent;
    private String iv;
    private String mimeType;
    private String fileUrl;
    private String fileName;
    private String replyToMessageId;
    private String replyToSenderId;
    private String replyToSenderUsername;
    private String replyToContent;
    private Date replyToSentAt;
    @Builder.Default
    private List<String> deliveredTo = new ArrayList<>();
    @Builder.Default
    private List<String> readBy = new ArrayList<>();
    private Date sentAt;
    private Date deliveredAt;
    private Date readAt;
    private Date editedAt;
    private Date deletedAt;
    private Date expiresAt;
}
