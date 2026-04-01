package com.privacychat.service;

import com.privacychat.repository.UserRepository;
import org.springframework.stereotype.Service;

@Service
public class PresenceService {

    private final UserRepository userRepository;

    public PresenceService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public void markOnline(String userId) {
        userRepository.markOnline(userId, true);
    }

    public void markOffline(String userId) {
        userRepository.markOnline(userId, false);
    }

    public void heartbeat(String userId) {
        userRepository.findById(userId).ifPresent(user -> userRepository.save(user));
    }
}
