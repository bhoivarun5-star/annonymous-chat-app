package com.privacychat.service;

import com.privacychat.dto.chat.ChatDetailResponse;
import com.privacychat.dto.chat.ChatSummaryResponse;
import com.privacychat.exception.ApiException;
import com.privacychat.model.ChatDoc;
import com.privacychat.model.ChatType;
import com.privacychat.model.UserDoc;
import com.privacychat.repository.ChatRepository;
import com.privacychat.repository.MessageRepository;
import com.privacychat.repository.UserRepository;
import com.privacychat.util.AppUtils;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ChatService {

    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;

    public ChatService(
        ChatRepository chatRepository,
        MessageRepository messageRepository,
        UserRepository userRepository
    ) {
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
    }

    public ChatDoc createDirectChat(String currentUserId, String otherUserId) {
        String pairKey = AppUtils.pairKey(currentUserId, otherUserId);
        return chatRepository.findDirectByPairKey(pairKey)
            .orElseGet(() -> {
                UserDoc current = requireUser(currentUserId);
                UserDoc other = requireUser(otherUserId);
                ChatDoc chat = ChatDoc.builder()
                    .id(UUID.randomUUID().toString())
                    .pairKey(pairKey)
                    .type(ChatType.DIRECT)
                    .title(null)
                    .createdBy(currentUserId)
                    .participantIds(List.of(currentUserId, otherUserId))
                    .participantUsernames(List.of(current.getUsername(), other.getUsername()))
                    .lastMessagePreview(null)
                    .lastMessageAt(new Date())
                    .lastActivityAt(new Date())
                    .expiresAt(new Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000))
                    .temporary(true)
                    .createdAt(new Date())
                    .updatedAt(new Date())
                    .build();
                return chatRepository.save(chat);
            });
    }

    public ChatDoc createGroupChat(String currentUserId, String title, List<String> participantIds) {
        Set<String> unique = new LinkedHashSet<>(participantIds);
        unique.add(currentUserId);
        if (unique.size() < 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A group chat needs at least two participants");
        }

        List<UserDoc> users = userRepository.findByIds(new ArrayList<>(unique));
        if (users.size() != unique.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "One or more participants were not found");
        }

        ChatDoc chat = ChatDoc.builder()
            .id(UUID.randomUUID().toString())
            .pairKey(null)
            .type(ChatType.GROUP)
            .title(title.trim())
            .createdBy(currentUserId)
            .participantIds(new ArrayList<>(unique))
            .participantUsernames(users.stream().map(UserDoc::getUsername).toList())
            .lastMessagePreview(null)
            .lastMessageAt(new Date())
            .lastActivityAt(new Date())
            .expiresAt(new Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000))
            .temporary(true)
            .createdAt(new Date())
            .updatedAt(new Date())
            .build();
        return chatRepository.save(chat);
    }

    public List<ChatSummaryResponse> listChats(String currentUserId) {
        return chatRepository.listChatsForUser(currentUserId).stream()
            .map(chat -> toSummary(chat, currentUserId))
            .toList();
    }

    public ChatDetailResponse getChatDetail(String currentUserId, String chatId) {
        ChatDoc chat = requireParticipant(currentUserId, chatId);
        return new ChatDetailResponse(
            chat.getId(),
            chat.getTitle(),
            chat.getType().name().toLowerCase(Locale.ROOT),
            chat.getParticipantIds(),
            chat.getParticipantUsernames(),
            AppUtils.toInstant(chat.getLastActivityAt())
        );
    }

    public void clearChat(String currentUserId, String chatId) {
        requireParticipant(currentUserId, chatId);
        messageRepository.deleteAllMessages(chatId);
        chatRepository.updateActivity(chatId, null, null, new Date(), new Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000));
    }

    public ChatDoc requireParticipant(String currentUserId, String chatId) {
        ChatDoc chat = chatRepository.findById(chatId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Chat not found"));
        if (!chat.getParticipantIds().contains(currentUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not allowed in this chat");
        }
        return chat;
    }

    public void touchChat(String chatId, String messageId, String preview) {
        chatRepository.updateActivity(
            chatId,
            messageId,
            preview,
            new Date(),
            new Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000)
        );
    }

    public List<String> participantIds(String chatId) {
        return chatRepository.findById(chatId)
            .map(ChatDoc::getParticipantIds)
            .orElseGet(List::of);
    }

    private ChatSummaryResponse toSummary(ChatDoc chat, String currentUserId) {
        UserDoc currentUser = requireUser(currentUserId);
        List<String> participantUsernames = chat.getParticipantUsernames() == null ? List.of() : chat.getParticipantUsernames();
        String currentUsername = currentUser.getUsername() == null ? "" : currentUser.getUsername();
        long unread = messageRepository.listRecent(chat.getId(), 100).stream()
            .filter(message -> !currentUserId.equals(message.getSenderId()))
            .filter(message -> message.getReadBy() == null || !message.getReadBy().contains(currentUserId))
            .count();
        return new ChatSummaryResponse(
            chat.getId(),
            chat.getType() == ChatType.GROUP
                ? (chat.getTitle() != null ? chat.getTitle() : "Group chat")
                : participantUsernames.stream()
                    .filter(username -> username != null && !username.equalsIgnoreCase(currentUsername))
                    .findFirst()
                    .orElse("Chat"),
            chat.getType().name().toLowerCase(Locale.ROOT),
            participantUsernames,
            chat.getLastMessagePreview(),
            AppUtils.toInstant(chat.getLastActivityAt()),
            unread
        );
    }

    private UserDoc requireUser(String userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
    }
}
