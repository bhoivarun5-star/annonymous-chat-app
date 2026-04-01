package com.privacychat.controller;

import com.privacychat.dto.message.MessageResponse;
import com.privacychat.dto.message.ReadReceiptRequest;
import com.privacychat.dto.message.SendMessageRequest;
import com.privacychat.service.MessageService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.privacychat.controller.ControllerAuthSupport.requireUserId;

@RestController
@RequestMapping("/api/chats/{chatId}/messages")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    @PostMapping
    public ResponseEntity<MessageResponse> send(
        Principal principal,
        @PathVariable String chatId,
        @Valid @RequestBody SendMessageRequest request
    ) {
        SendMessageRequest effective = new SendMessageRequest(
            chatId,
            request.content(),
            request.fileUrl(),
            request.fileName(),
            request.mimeType(),
            request.replyToMessageId()
        );
        return ResponseEntity.ok(messageService.sendMessage(requireUserId(principal), effective));
    }

    @GetMapping
    public List<MessageResponse> list(
        Principal principal,
        @PathVariable String chatId,
        @RequestParam(name = "limit", defaultValue = "50") int limit,
        @RequestParam(name = "before", required = false) Instant before
    ) {
        return messageService.listMessages(requireUserId(principal), chatId, limit, before == null ? null : Date.from(before));
    }

    @PutMapping("/read")
    public ResponseEntity<Map<String, Object>> markRead(
        Principal principal,
        @PathVariable String chatId,
        @Valid @RequestBody ReadReceiptRequest request
    ) {
        messageService.markChatRead(requireUserId(principal), chatId, request.messageId());
        return ResponseEntity.ok(Map.of("message", "Messages marked as read"));
    }

    @DeleteMapping("/{messageId}")
    public ResponseEntity<Map<String, Object>> delete(
        Principal principal,
        @PathVariable String chatId,
        @PathVariable String messageId
    ) {
        messageService.deleteMessage(requireUserId(principal), chatId, messageId);
        return ResponseEntity.ok(Map.of("message", "Message deleted"));
    }
}
