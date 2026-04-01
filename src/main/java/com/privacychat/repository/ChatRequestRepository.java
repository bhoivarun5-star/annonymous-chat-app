package com.privacychat.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.privacychat.model.ChatRequestDoc;
import com.privacychat.model.ChatRequestStatus;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Comparator;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class ChatRequestRepository {

    private final Firestore firestore;
    private final LocalDataStore localDataStore;
    private final StorageMode storageMode;

    public ChatRequestRepository(Firestore firestore, LocalDataStore localDataStore, StorageMode storageMode) {
        this.firestore = firestore;
        this.localDataStore = localDataStore;
        this.storageMode = storageMode;
    }

    public ChatRequestDoc create(ChatRequestDoc request) {
        if (request.getId() == null || request.getId().isBlank()) {
            request.setId(UUID.randomUUID().toString());
        }
        if (storageMode.isLocal()) {
            localDataStore.chatRequests().put(request.getId(), request);
            return request;
        }
        FirestoreSupport.await(firestore.collection("chatRequests").document(request.getId()).set(request));
        return request;
    }

    public Optional<ChatRequestDoc> findById(String requestId) {
        if (storageMode.isLocal()) {
            return Optional.ofNullable(localDataStore.chatRequests().get(requestId));
        }
        DocumentSnapshot snapshot = FirestoreSupport.await(firestore.collection("chatRequests").document(requestId).get());
        return snapshot.exists() ? Optional.ofNullable(snapshot.toObject(ChatRequestDoc.class)) : Optional.empty();
    }

    public Optional<ChatRequestDoc> findPendingByPairKey(String pairKey) {
        if (storageMode.isLocal()) {
            return localDataStore.chatRequests().values().stream()
                .filter(request -> pairKey != null && pairKey.equals(request.getPairKey()))
                .filter(request -> request.getStatus() == ChatRequestStatus.PENDING)
                .findFirst();
        }
        List<ChatRequestDoc> requests = new ArrayList<>();
        Query query = firestore.collection("chatRequests")
            .whereEqualTo("pairKey", pairKey)
            .limit(25);
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            ChatRequestDoc request = snapshot.toObject(ChatRequestDoc.class);
            if (request != null && request.getStatus() == ChatRequestStatus.PENDING) {
                requests.add(request);
            }
        });
        return requests.stream().findFirst();
    }

    public List<ChatRequestDoc> listIncoming(String receiverId) {
        return listByField("receiverId", receiverId).stream()
            .filter(request -> request.getStatus() == ChatRequestStatus.PENDING)
            .toList();
    }

    public List<ChatRequestDoc> listOutgoing(String senderId) {
        return listByField("senderId", senderId);
    }

    public void updateStatus(String requestId, ChatRequestStatus status, String chatId) {
        if (storageMode.isLocal()) {
            findById(requestId).ifPresent(request -> {
                request.setStatus(status);
                request.setChatId(chatId);
                request.setUpdatedAt(new Date());
                createOrUpdate(request);
            });
            return;
        }
        firestore.collection("chatRequests").document(requestId).update(
            "status", status.name(),
            "chatId", chatId,
            "updatedAt", new Date()
        );
    }

    public long countPending() {
        if (storageMode.isLocal()) {
            return localDataStore.chatRequests().values().stream()
                .filter(request -> request.getStatus() == ChatRequestStatus.PENDING)
                .count();
        }
        return FirestoreSupport.await(
            firestore.collection("chatRequests")
                .whereEqualTo("status", ChatRequestStatus.PENDING.name())
                .get()
        ).size();
    }

    private List<ChatRequestDoc> listByField(String field, String value) {
        if (storageMode.isLocal()) {
            return localDataStore.chatRequests().values().stream()
                .filter(request -> matches(request, field, value))
                .sorted(Comparator.comparing(ChatRequestDoc::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        }
        List<ChatRequestDoc> requests = new ArrayList<>();
        Query query = firestore.collection("chatRequests")
            .whereEqualTo(field, value);
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            ChatRequestDoc request = snapshot.toObject(ChatRequestDoc.class);
            if (request != null) {
                requests.add(request);
            }
        });
        requests.sort(Comparator.comparing(ChatRequestDoc::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return requests;
    }

    private boolean matches(ChatRequestDoc request, String field, String value) {
        if ("receiverId".equals(field)) {
            return value != null && value.equals(request.getReceiverId());
        }
        if ("senderId".equals(field)) {
            return value != null && value.equals(request.getSenderId());
        }
        return false;
    }

    private void createOrUpdate(ChatRequestDoc request) {
        if (request.getId() != null) {
            localDataStore.chatRequests().put(request.getId(), request);
        }
    }
}
