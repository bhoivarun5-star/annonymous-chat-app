package com.privacychat.model;

import java.util.Date;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequestDoc {
    private String id;
    private String pairKey;
    private String senderId;
    private String senderUsername;
    private String receiverId;
    private String receiverUsername;
    private ChatRequestStatus status;
    private String chatId;
    private String message;
    private Date createdAt;
    private Date updatedAt;
}
