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
public class UserDoc {
    private String id;
    private String username;
    private String email;
    private String passwordHash;
    private UserRole role;
    private Boolean discoverable;
    private Boolean online;
    private PresenceState presenceState;
    private Double latitude;
    private Double longitude;
    private Date locationUpdatedAt;
    private Date lastSeenAt;
    private String bio;
    private String avatarUrl;
    private Date createdAt;
    private Date updatedAt;
}
