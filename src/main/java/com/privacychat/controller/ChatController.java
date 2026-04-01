package com.privacychat.controller;

import com.privacychat.dto.chat.ChatDetailResponse;
import com.privacychat.dto.chat.ChatSummaryResponse;
import com.privacychat.dto.chat.CreateGroupChatRequest;
import com.privacychat.model.ChatDoc;
import com.privacychat.service.ChatService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.privacychat.controller.ControllerAuthSupport.requireUserId;

@RestController
@RequestMapping("/api/chats")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping
    public List<ChatSummaryResponse> listChats(Principal principal) {
        return chatService.listChats(requireUserId(principal));
    }

    @GetMapping("/{chatId}")
    public ChatDetailResponse detail(Principal principal, @PathVariable String chatId) {
        return chatService.getChatDetail(requireUserId(principal), chatId);
    }

    @PostMapping("/group")
    public ResponseEntity<ChatDetailResponse> createGroup(
        Principal principal,
        @Valid @RequestBody CreateGroupChatRequest request
    ) {
        String userId = requireUserId(principal);
        ChatDoc chat = chatService.createGroupChat(userId, request.title(), request.participantIds());
        return ResponseEntity.ok(chatService.getChatDetail(userId, chat.getId()));
    }

    @PostMapping("/{chatId}/clear")
    public ResponseEntity<Map<String, Object>> clear(Principal principal, @PathVariable String chatId) {
        chatService.clearChat(requireUserId(principal), chatId);
        return ResponseEntity.ok(Map.of("message", "Chat cleared"));
    }
}
