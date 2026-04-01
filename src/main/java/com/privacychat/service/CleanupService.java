package com.privacychat.service;

import com.privacychat.config.AppProperties;
import com.privacychat.model.ChatDoc;
import com.privacychat.repository.ActivityRepository;
import com.privacychat.repository.ChatRepository;
import com.privacychat.repository.MessageRepository;
import java.util.Date;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class CleanupService {

    private final AppProperties properties;
    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final ActivityRepository activityRepository;

    public CleanupService(
        AppProperties properties,
        ChatRepository chatRepository,
        MessageRepository messageRepository,
        ActivityRepository activityRepository
    ) {
        this.properties = properties;
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.activityRepository = activityRepository;
    }

    @Scheduled(fixedDelay = 600000)
    public void purgeExpiredChats() {
        try {
            Date cutoff = new Date(System.currentTimeMillis() - properties.cleanupHours() * 60L * 60L * 1000L);
            for (ChatDoc chat : chatRepository.findExpiredChats(cutoff)) {
                messageRepository.deleteAllMessages(chat.getId());
                chatRepository.delete(chat.getId());
                activityRepository.log("CHAT_EXPIRED", chat.getCreatedBy(), null, chat.getId(), "chat auto-deleted");
            }
        } catch (Exception ignored) {
            // Local dev can run without Firebase credentials; skip cleanup instead of spamming logs.
        }
    }
}
