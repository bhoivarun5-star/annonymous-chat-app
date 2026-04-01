package com.privacychat.controller;

import com.privacychat.dto.chat.ChatDetailResponse;
import com.privacychat.dto.chat.ChatRequestResponse;
import com.privacychat.dto.chat.RequestActionRequest;
import com.privacychat.dto.chat.SendChatRequest;
import com.privacychat.service.ChatRequestService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.privacychat.controller.ControllerAuthSupport.requireUserId;

@RestController
@RequestMapping("/api/chat-requests")
public class ChatRequestController {

    private final ChatRequestService chatRequestService;

    public ChatRequestController(ChatRequestService chatRequestService) {
        this.chatRequestService = chatRequestService;
    }

    @PostMapping
    public ResponseEntity<ChatRequestResponse> send(
        Principal principal,
        @Valid @RequestBody SendChatRequest request
    ) {
        return ResponseEntity.ok(chatRequestService.sendRequest(requireUserId(principal), request.receiverId(), request.message()));
    }

    @GetMapping("/incoming")
    public List<ChatRequestResponse> incoming(Principal principal) {
        return chatRequestService.listIncoming(requireUserId(principal));
    }

    @GetMapping("/outgoing")
    public List<ChatRequestResponse> outgoing(Principal principal) {
        return chatRequestService.listOutgoing(requireUserId(principal));
    }

    @PostMapping("/{requestId}/accept")
    public ResponseEntity<ChatDetailResponse> accept(
        Principal principal,
        @PathVariable String requestId
    ) {
        return ResponseEntity.ok(chatRequestService.acceptRequest(requireUserId(principal), requestId));
    }

    @PostMapping("/{requestId}/reject")
    public ResponseEntity<ChatRequestResponse> reject(
        Principal principal,
        @PathVariable String requestId
    ) {
        return ResponseEntity.ok(chatRequestService.rejectRequest(requireUserId(principal), requestId));
    }
}
