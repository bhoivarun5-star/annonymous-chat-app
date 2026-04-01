package com.privacychat.service;

import com.privacychat.dto.message.MessageResponse;
import com.privacychat.dto.message.SendMessageRequest;
import com.privacychat.exception.ApiException;
import com.privacychat.model.ChatDoc;
import com.privacychat.model.MessageDoc;
import com.privacychat.model.MessageStatus;
import com.privacychat.model.MessageType;
import com.privacychat.model.ReactionDoc;
import com.privacychat.model.UserDoc;
import com.privacychat.repository.ActivityRepository;
import com.privacychat.repository.ChatRepository;
import com.privacychat.repository.MessageRepository;
import com.privacychat.repository.UserRepository;
import com.privacychat.util.AppUtils;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class MessageService {

    private final ChatService chatService;
    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final EncryptionService encryptionService;
    private final ActivityRepository activityRepository;

    public MessageService(
        ChatService chatService,
        ChatRepository chatRepository,
        MessageRepository messageRepository,
        UserRepository userRepository,
        EncryptionService encryptionService,
        ActivityRepository activityRepository
    ) {
        this.chatService = chatService;
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.encryptionService = encryptionService;
        this.activityRepository = activityRepository;
    }

    public MessageResponse sendMessage(String senderId, SendMessageRequest request) {
        ChatDoc chat = chatService.requireParticipant(senderId, request.chatId());
        UserDoc sender = requireUser(senderId);

        String content = request.content() == null ? "" : request.content().trim();
        boolean hasAttachment = request.fileUrl() != null && !request.fileUrl().isBlank();
        String replyToMessageId = trimToNull(request.replyToMessageId());
        MessageDoc replyToMessage = null;
        if (replyToMessageId != null) {
            replyToMessage = messageRepository.findById(chat.getId(), replyToMessageId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Reply target not found"));
        }
        if (content.isBlank() && !hasAttachment) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Message content or attachment is required");
        }

        EncryptionService.EncryptedPayload encrypted = encryptionService.encrypt(content);
        MessageType type = hasAttachment ? MessageType.ATTACHMENT : MessageType.TEXT;
        String preview = content.isBlank() ? "Attachment" : content;

        MessageDoc message = MessageDoc.builder()
            .id(null)
            .chatId(chat.getId())
            .senderId(senderId)
            .senderUsername(sender.getUsername())
            .type(type)
            .status(MessageStatus.SENT)
            .encryptedContent(encrypted.cipherText())
            .iv(encrypted.iv())
            .fileUrl(request.fileUrl())
            .fileName(request.fileName())
            .mimeType(request.mimeType())
            .replyToMessageId(replyToMessage != null ? replyToMessage.getId() : null)
            .replyToSenderId(replyToMessage != null ? replyToMessage.getSenderId() : null)
            .replyToSenderUsername(replyToMessage != null ? replyToMessage.getSenderUsername() : null)
            .replyToContent(replyToMessage != null ? replyPreview(replyToMessage) : null)
            .replyToSentAt(replyToMessage != null ? replyToMessage.getSentAt() : null)
            .sentAt(new Date())
            .expiresAt(new Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000))
            .build();

        messageRepository.createMessage(chat.getId(), message);
        chatService.touchChat(chat.getId(), message.getId(), preview);
        activityRepository.log("MESSAGE_SENT", senderId, null, chat.getId(), "message sent");
        return toResponse(message, List.of());
    }

    public List<MessageResponse> listMessages(String userId, String chatId, int limit, Date before) {
        chatService.requireParticipant(userId, chatId);
        List<MessageDoc> messages = before == null
            ? messageRepository.listRecent(chatId, limit)
            : messageRepository.listBefore(chatId, limit, before);
        List<MessageResponse> responses = new ArrayList<>();
        for (int i = messages.size() - 1; i >= 0; i--) {
            responses.add(toResponse(messages.get(i), reactionLabels(chatId, messages.get(i).getId())));
        }
        return responses;
    }

    public void markChatRead(String userId, String chatId, String messageId) {
        chatService.requireParticipant(userId, chatId);
        List<MessageDoc> messages = messageRepository.listRecent(chatId, 500);
        for (MessageDoc message : messages) {
            if (!userId.equals(message.getSenderId())) {
                messageRepository.updateRead(chatId, message.getId(), userId);
            }
            if (message.getId().equals(messageId)) {
                break;
            }
        }
    }

    public void markDelivered(String userId, String chatId, String messageId) {
        chatService.requireParticipant(userId, chatId);
        messageRepository.updateDelivered(chatId, messageId, userId);
    }

    public void deleteMessage(String userId, String chatId, String messageId) {
        chatService.requireParticipant(userId, chatId);
        MessageDoc message = messageRepository.findById(chatId, messageId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Message not found"));
        if (!userId.equals(message.getSenderId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only delete your own messages");
        }
        messageRepository.deleteMessage(chatId, messageId);
    }

    public String decrypt(MessageDoc message) {
        if (message.getEncryptedContent() == null || message.getIv() == null) {
            return "";
        }
        return encryptionService.decrypt(message.getEncryptedContent(), message.getIv());
    }

    private MessageResponse toResponse(MessageDoc message, List<String> reactions) {
        return new MessageResponse(
            message.getId(),
            message.getChatId(),
            message.getSenderId(),
            message.getSenderUsername(),
            decrypt(message),
            message.getStatus() != null ? message.getStatus().name().toLowerCase(Locale.ROOT) : "sent",
            message.getType() != null ? message.getType().name().toLowerCase(Locale.ROOT) : "text",
            message.getFileUrl(),
            message.getFileName(),
            message.getMimeType(),
            AppUtils.toInstant(message.getSentAt()),
            AppUtils.toInstant(message.getDeliveredAt()),
            AppUtils.toInstant(message.getReadAt()),
            message.getReplyToMessageId(),
            message.getReplyToSenderId(),
            message.getReplyToSenderUsername(),
            message.getReplyToContent(),
            AppUtils.toInstant(message.getReplyToSentAt()),
            reactions
        );
    }

    private List<String> reactionLabels(String chatId, String messageId) {
        return messageRepository.listReactions(chatId, messageId).stream()
            .collect(java.util.stream.Collectors.groupingBy(ReactionDoc::getEmoji, java.util.stream.Collectors.counting()))
            .entrySet().stream()
            .map(entry -> entry.getKey() + " " + entry.getValue())
            .toList();
    }

    private String replyPreview(MessageDoc message) {
        String content = decrypt(message);
        if (AppUtils.hasText(content)) {
            return content;
        }
        if (AppUtils.hasText(message.getFileName())) {
            return "Attachment: " + message.getFileName();
        }
        return message.getType() == MessageType.ATTACHMENT ? "Attachment" : "Message";
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private UserDoc requireUser(String userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
    }
}
