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
public class ActivityDoc {
    private String id;
    private String type;
    private String actorId;
    private String targetId;
    private String chatId;
    private String summary;
    private Date createdAt;
}
