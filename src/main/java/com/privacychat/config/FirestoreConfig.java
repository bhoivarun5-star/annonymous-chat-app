package com.privacychat.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.AccessToken;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.cloud.FirestoreClient;
import com.privacychat.util.AppUtils;
import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FirestoreConfig {

    private static final Logger log = LoggerFactory.getLogger(FirestoreConfig.class);

    @Bean
    public FirebaseApp firebaseApp(AppProperties properties) throws IOException {
        FirebaseOptions.Builder builder = FirebaseOptions.builder()
            .setProjectId(properties.firebase().projectId());

        GoogleCredentials credentials = resolveCredentials(properties);
        if (credentials == null) {
            // Fall back to a local dev-safe client when no service account is supplied.
            // Production deployments should still provide a real Firebase credential source.
            builder.setCredentials(localCredentials());
        } else {
            builder.setCredentials(credentials);
        }

        if (FirebaseApp.getApps().isEmpty()) {
            return FirebaseApp.initializeApp(builder.build());
        }
        return FirebaseApp.getInstance();
    }

    @Bean
    public Firestore firestore(FirebaseApp firebaseApp) {
        return FirestoreClient.getFirestore(firebaseApp);
    }

    private GoogleCredentials resolveCredentials(AppProperties properties) throws IOException {
        String credentialsJson = properties.firebase().credentialsJson();
        if (AppUtils.hasText(credentialsJson)) {
            return GoogleCredentials.fromStream(
                new ByteArrayInputStream(credentialsJson.getBytes(StandardCharsets.UTF_8))
            );
        }

        String credentialsPath = properties.firebase().credentialsPath();
        String googleCredentialsPath = System.getenv("GOOGLE_APPLICATION_CREDENTIALS");
        String effectivePath = AppUtils.hasText(credentialsPath) ? credentialsPath : googleCredentialsPath;
        if (!AppUtils.hasText(effectivePath)) {
            return null;
        }

        try (InputStream inputStream = new FileInputStream(effectivePath)) {
            return GoogleCredentials.fromStream(inputStream);
        } catch (IOException ex) {
            throw new IOException("Unable to read Firebase credentials from " + effectivePath, ex);
        }
    }

    private GoogleCredentials localCredentials() {
        return GoogleCredentials.create(
            new AccessToken("local-dev", new Date(System.currentTimeMillis() + 86_400_000L))
        );
    }
}
