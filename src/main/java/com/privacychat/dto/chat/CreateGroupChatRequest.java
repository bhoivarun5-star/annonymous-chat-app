package com.privacychat.dto.chat;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

public record CreateGroupChatRequest(
    @NotBlank String title,
    @NotEmpty List<String> participantIds
) {}
