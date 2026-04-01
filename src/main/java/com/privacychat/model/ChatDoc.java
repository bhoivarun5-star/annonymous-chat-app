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
public class ChatDoc {
    private String id;
    private String pairKey;
    private ChatType type;
    private String title;
    private String createdBy;
    @Builder.Default
    private List<String> participantIds = new ArrayList<>();
    @Builder.Default
    private List<String> participantUsernames = new ArrayList<>();
    private String lastMessagePreview;
    private String lastMessageId;
    private Date lastMessageAt;
    private Date lastActivityAt;
    private Date expiresAt;
    private Boolean temporary;
    private Date createdAt;
    private Date updatedAt;
}
