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
public class ReactionDoc {
    private String id;
    private String messageId;
    private String chatId;
    private String userId;
    private String emoji;
    private Date createdAt;
}
