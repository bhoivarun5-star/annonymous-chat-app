package com.privacychat.controller;

import com.privacychat.dto.message.ReactionRequest;
import com.privacychat.service.ReactionService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.privacychat.controller.ControllerAuthSupport.requireUserId;

@RestController
@RequestMapping("/api/reactions")
public class ReactionController {

    private final ReactionService reactionService;

    public ReactionController(ReactionService reactionService) {
        this.reactionService = reactionService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> react(
        Principal principal,
        @Valid @RequestBody ReactionRequest request
    ) {
        List<String> reactions = reactionService.react(requireUserId(principal), request.chatId(), request.messageId(), request.emoji());
        return ResponseEntity.ok(Map.of("reactions", reactions));
    }

    @DeleteMapping
    public ResponseEntity<Map<String, Object>> remove(
        Principal principal,
        @RequestParam String chatId,
        @RequestParam String messageId
    ) {
        reactionService.removeReaction(requireUserId(principal), chatId, messageId);
        return ResponseEntity.ok(Map.of("message", "Reaction removed"));
    }

    @GetMapping
    public List<String> list(
        Principal principal,
        @RequestParam String chatId,
        @RequestParam String messageId
    ) {
        return reactionService.groupedReactions(chatId, messageId);
    }
}
