package com.privacychat.controller;

import com.privacychat.dto.moderation.BlockRequest;
import com.privacychat.dto.moderation.ReportRequest;
import com.privacychat.model.BlockDoc;
import com.privacychat.model.ReportDoc;
import com.privacychat.service.ModerationService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.privacychat.controller.ControllerAuthSupport.requireUserId;

@RestController
@RequestMapping("/api/moderation")
public class ModerationController {

    private final ModerationService moderationService;

    public ModerationController(ModerationService moderationService) {
        this.moderationService = moderationService;
    }

    @PostMapping("/block")
    public ResponseEntity<BlockDoc> block(Principal principal, @Valid @RequestBody BlockRequest request) {
        return ResponseEntity.ok(moderationService.block(requireUserId(principal), request.targetId()));
    }

    @DeleteMapping("/block")
    public ResponseEntity<Map<String, Object>> unblock(Principal principal, @Valid @RequestBody BlockRequest request) {
        moderationService.unblock(requireUserId(principal), request.targetId());
        return ResponseEntity.ok(Map.of("message", "User unblocked"));
    }

    @PostMapping("/report")
    public ResponseEntity<ReportDoc> report(Principal principal, @Valid @RequestBody ReportRequest request) {
        return ResponseEntity.ok(moderationService.report(requireUserId(principal), request.targetId(), request.reason()));
    }
}
