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
public class ReportDoc {
    private String id;
    private String reporterId;
    private String targetId;
    private String reason;
    private Date createdAt;
}
