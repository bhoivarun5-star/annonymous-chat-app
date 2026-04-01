package com.privacychat.service;

import com.privacychat.exception.ApiException;
import com.privacychat.model.ReactionDoc;
import com.privacychat.repository.ActivityRepository;
import com.privacychat.repository.MessageRepository;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ReactionService {

    private final ChatService chatService;
    private final MessageRepository messageRepository;
    private final ActivityRepository activityRepository;

    public ReactionService(
        ChatService chatService,
        MessageRepository messageRepository,
        ActivityRepository activityRepository
    ) {
        this.chatService = chatService;
        this.messageRepository = messageRepository;
        this.activityRepository = activityRepository;
    }

    public List<String> react(String userId, String chatId, String messageId, String emoji) {
        chatService.requireParticipant(userId, chatId);
        String cleanEmoji = emoji == null ? "" : emoji.trim();
        if (cleanEmoji.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Emoji is required");
        }

        List<ReactionDoc> reactions = messageRepository.listReactions(chatId, messageId);
        ReactionDoc existing = reactions.stream()
            .filter(reaction -> userId.equals(reaction.getUserId()))
            .findFirst()
            .orElse(null);

        if (existing != null) {
            if (cleanEmoji.equals(existing.getEmoji())) {
                messageRepository.deleteReaction(chatId, messageId, existing.getId());
                activityRepository.log("REACTION_REMOVED", userId, null, chatId, "reaction removed");
                return groupedReactions(chatId, messageId);
            }
            messageRepository.deleteReaction(chatId, messageId, existing.getId());
        }

        messageRepository.saveReaction(
            chatId,
            messageId,
            ReactionDoc.builder()
                .id(null)
                .messageId(messageId)
                .chatId(chatId)
                .userId(userId)
                .emoji(cleanEmoji)
                .createdAt(new Date())
                .build()
        );
        activityRepository.log("REACTION_ADDED", userId, null, chatId, "reaction added");
        return groupedReactions(chatId, messageId);
    }

    public List<String> groupedReactions(String chatId, String messageId) {
        return messageRepository.listReactions(chatId, messageId).stream()
            .collect(java.util.stream.Collectors.groupingBy(ReactionDoc::getEmoji, java.util.stream.Collectors.counting()))
            .entrySet().stream()
            .map(entry -> entry.getKey() + " " + entry.getValue())
            .toList();
    }

    public void removeReaction(String userId, String chatId, String messageId) {
        chatService.requireParticipant(userId, chatId);
        messageRepository.listReactions(chatId, messageId).stream()
            .filter(reaction -> userId.equals(reaction.getUserId()))
            .findFirst()
            .ifPresent(reaction -> {
                messageRepository.deleteReaction(chatId, messageId, reaction.getId());
                activityRepository.log("REACTION_REMOVED", userId, null, chatId, "reaction removed");
            });
    }
}
