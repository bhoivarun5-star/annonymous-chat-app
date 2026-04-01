package com.privacychat.service;

import com.privacychat.exception.ApiException;
import com.privacychat.model.BlockDoc;
import com.privacychat.model.ReportDoc;
import com.privacychat.repository.ActivityRepository;
import com.privacychat.repository.ModerationRepository;
import com.privacychat.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ModerationService {

    private final UserRepository userRepository;
    private final ModerationRepository moderationRepository;
    private final ActivityRepository activityRepository;

    public ModerationService(
        UserRepository userRepository,
        ModerationRepository moderationRepository,
        ActivityRepository activityRepository
    ) {
        this.userRepository = userRepository;
        this.moderationRepository = moderationRepository;
        this.activityRepository = activityRepository;
    }

    public BlockDoc block(String blockerId, String targetId) {
        ensureTargetExists(targetId);
        if (blockerId.equals(targetId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot block yourself");
        }
        BlockDoc block = moderationRepository.block(blockerId, targetId);
        activityRepository.log("USER_BLOCKED", blockerId, targetId, null, "user blocked");
        return block;
    }

    public void unblock(String blockerId, String targetId) {
        moderationRepository.unblock(blockerId, targetId);
        activityRepository.log("USER_UNBLOCKED", blockerId, targetId, null, "user unblocked");
    }

    public ReportDoc report(String reporterId, String targetId, String reason) {
        ensureTargetExists(targetId);
        if (reporterId.equals(targetId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot report yourself");
        }
        ReportDoc report = moderationRepository.report(reporterId, targetId, reason);
        activityRepository.log("USER_REPORTED", reporterId, targetId, null, "user reported");
        return report;
    }

    private void ensureTargetExists(String targetId) {
        userRepository.findById(targetId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Target user not found"));
    }
}
