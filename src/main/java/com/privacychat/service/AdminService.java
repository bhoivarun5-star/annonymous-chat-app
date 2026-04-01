package com.privacychat.service;

import com.privacychat.dto.admin.ActivityResponse;
import com.privacychat.dto.admin.AdminStatsResponse;
import com.privacychat.model.ActivityDoc;
import com.privacychat.repository.ActivityRepository;
import com.privacychat.repository.ChatRepository;
import com.privacychat.repository.ChatRequestRepository;
import com.privacychat.repository.MessageRepository;
import com.privacychat.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final ChatRequestRepository chatRequestRepository;
    private final ActivityRepository activityRepository;

    public AdminService(
        UserRepository userRepository,
        ChatRepository chatRepository,
        MessageRepository messageRepository,
        ChatRequestRepository chatRequestRepository,
        ActivityRepository activityRepository
    ) {
        this.userRepository = userRepository;
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.chatRequestRepository = chatRequestRepository;
        this.activityRepository = activityRepository;
    }

    public AdminStatsResponse stats() {
        return new AdminStatsResponse(
            userRepository.countUsers(),
            userRepository.countOnlineUsers(),
            chatRepository.countChats(),
            messageRepository.countMessages(),
            chatRequestRepository.countPending()
        );
    }

    public List<ActivityResponse> activityFeed(int limit) {
        return activityRepository.latest(limit).stream()
            .map(this::toResponse)
            .toList();
    }

    private ActivityResponse toResponse(ActivityDoc activity) {
        return new ActivityResponse(
            activity.getId(),
            activity.getType(),
            activity.getActorId(),
            activity.getTargetId(),
            activity.getChatId(),
            activity.getSummary(),
            activity.getCreatedAt() == null ? null : activity.getCreatedAt().toInstant()
        );
    }
}
