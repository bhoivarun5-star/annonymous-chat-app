package com.privacychat.repository;

import com.google.api.core.ApiFuture;
import com.privacychat.exception.ApiException;
import java.util.concurrent.ExecutionException;
import org.springframework.http.HttpStatus;

public final class FirestoreSupport {

    private FirestoreSupport() {
    }

    public static <T> T await(ApiFuture<T> future) {
        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Firestore operation interrupted");
        } catch (ExecutionException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, rootMessage(ex));
        }
    }

    public static String rootMessage(Exception exception) {
        Throwable cause = exception.getCause();
        return cause != null && cause.getMessage() != null ? cause.getMessage() : exception.getMessage();
    }
}
