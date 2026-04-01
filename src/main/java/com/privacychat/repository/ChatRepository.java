package com.privacychat.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.privacychat.model.ChatDoc;
import java.util.ArrayList;
import java.util.Date;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class ChatRepository {

    private final Firestore firestore;
    private final LocalDataStore localDataStore;
    private final StorageMode storageMode;

    public ChatRepository(Firestore firestore, LocalDataStore localDataStore, StorageMode storageMode) {
        this.firestore = firestore;
        this.localDataStore = localDataStore;
        this.storageMode = storageMode;
    }

    public ChatDoc save(ChatDoc chat) {
        if (storageMode.isLocal()) {
            localDataStore.chats().put(chat.getId(), chat);
            return chat;
        }
        FirestoreSupport.await(firestore.collection("chats").document(chat.getId()).set(chat));
        return chat;
    }

    public Optional<ChatDoc> findById(String chatId) {
        if (storageMode.isLocal()) {
            return Optional.ofNullable(localDataStore.chats().get(chatId));
        }
        DocumentSnapshot snapshot = FirestoreSupport.await(firestore.collection("chats").document(chatId).get());
        return snapshot.exists() ? Optional.ofNullable(snapshot.toObject(ChatDoc.class)) : Optional.empty();
    }

    public Optional<ChatDoc> findDirectByPairKey(String pairKey) {
        if (storageMode.isLocal()) {
            return localDataStore.chats().values().stream()
                .filter(chat -> pairKey != null && pairKey.equals(chat.getPairKey()))
                .findFirst();
        }
        List<ChatDoc> chats = new ArrayList<>();
        FirestoreSupport.await(
            firestore.collection("chats")
                .whereEqualTo("pairKey", pairKey)
                .limit(1)
                .get()
        ).forEach(snapshot -> {
            ChatDoc chat = snapshot.toObject(ChatDoc.class);
            if (chat != null) {
                chats.add(chat);
            }
        });
        return chats.stream().findFirst();
    }

    public List<ChatDoc> listChatsForUser(String userId) {
        if (storageMode.isLocal()) {
            return localDataStore.chats().values().stream()
                .filter(chat -> chat.getParticipantIds() != null && chat.getParticipantIds().contains(userId))
                .sorted(Comparator.comparing(ChatDoc::getLastActivityAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        }
        List<ChatDoc> chats = new ArrayList<>();
        Query query = firestore.collection("chats")
            .whereArrayContains("participantIds", userId);
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            ChatDoc chat = snapshot.toObject(ChatDoc.class);
            if (chat != null) {
                chats.add(chat);
            }
        });
        chats.sort(Comparator.comparing(ChatDoc::getLastActivityAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return chats;
    }

    public List<ChatDoc> findExpiredChats(Date cutoff) {
        if (storageMode.isLocal()) {
            return localDataStore.chats().values().stream()
                .filter(chat -> Boolean.TRUE.equals(chat.getTemporary()))
                .filter(chat -> chat.getLastActivityAt() != null && !chat.getLastActivityAt().after(cutoff))
                .toList();
        }
        List<ChatDoc> chats = new ArrayList<>();
        Query query = firestore.collection("chats")
            .whereEqualTo("temporary", true);
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            ChatDoc chat = snapshot.toObject(ChatDoc.class);
            if (chat != null && chat.getLastActivityAt() != null && !chat.getLastActivityAt().after(cutoff)) {
                chats.add(chat);
            }
        });
        return chats;
    }

    public void delete(String chatId) {
        if (storageMode.isLocal()) {
            localDataStore.chats().remove(chatId);
            return;
        }
        FirestoreSupport.await(firestore.collection("chats").document(chatId).delete());
    }

    public void updateActivity(String chatId, String messageId, String preview, Date lastActivityAt, Date expiresAt) {
        if (storageMode.isLocal()) {
            findById(chatId).ifPresent(chat -> {
                chat.setLastMessageId(messageId);
                chat.setLastMessagePreview(preview);
                chat.setLastMessageAt(lastActivityAt);
                chat.setLastActivityAt(lastActivityAt);
                chat.setExpiresAt(expiresAt);
                chat.setUpdatedAt(new Date());
                save(chat);
            });
            return;
        }
        firestore.collection("chats").document(chatId).update(
            "lastMessageId", messageId,
            "lastMessagePreview", preview,
            "lastMessageAt", lastActivityAt,
            "lastActivityAt", lastActivityAt,
            "expiresAt", expiresAt,
            "updatedAt", new Date()
        );
    }

    public long countChats() {
        if (storageMode.isLocal()) {
            return localDataStore.chats().size();
        }
        return FirestoreSupport.await(firestore.collection("chats").get()).size();
    }
}
