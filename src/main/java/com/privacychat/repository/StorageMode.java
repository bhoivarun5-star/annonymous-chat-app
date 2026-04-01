package com.privacychat.repository;

import com.privacychat.config.AppProperties;
import com.privacychat.util.AppUtils;
import org.springframework.stereotype.Component;

@Component
public class StorageMode {

    private final boolean local;

    public StorageMode(AppProperties properties) {
        String credentialsPath = properties.firebase() == null ? null : properties.firebase().credentialsPath();
        String credentialsJson = properties.firebase() == null ? null : properties.firebase().credentialsJson();
        String googleCredentials = System.getenv("GOOGLE_APPLICATION_CREDENTIALS");
        String emulatorHost = System.getenv("FIRESTORE_EMULATOR_HOST");
        this.local = !AppUtils.hasText(credentialsPath)
            && !AppUtils.hasText(credentialsJson)
            && !AppUtils.hasText(googleCredentials)
            && !AppUtils.hasText(emulatorHost);
    }

    public boolean isLocal() {
        return local;
    }
}
