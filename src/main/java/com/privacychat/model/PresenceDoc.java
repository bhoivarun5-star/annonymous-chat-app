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
public class PresenceDoc {
    private String userId;
    private Boolean online;
    private String chatId;
    private Date lastSeenAt;
    private Date updatedAt;
}
