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
public class BlockDoc {
    private String id;
    private String blockerId;
    private String blockedId;
    private Date createdAt;
}
