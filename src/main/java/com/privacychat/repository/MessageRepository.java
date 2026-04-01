package com.privacychat.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.privacychat.model.MessageDoc;
import com.privacychat.model.ReactionDoc;
import java.util.ArrayList;
import java.util.Date;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class MessageRepository {

    private final Firestore firestore;
    private final LocalDataStore localDataStore;
    private final StorageMode storageMode;

    public MessageRepository(Firestore firestore, LocalDataStore localDataStore, StorageMode storageMode) {
        this.firestore = firestore;
        this.localDataStore = localDataStore;
        this.storageMode = storageMode;
    }

    public MessageDoc createMessage(String chatId, MessageDoc message) {
        if (message.getId() == null || message.getId().isBlank()) {
            message.setId(UUID.randomUUID().toString());
        }
        message.setChatId(chatId);
        if (storageMode.isLocal()) {
            localDataStore.messages().put(localDataStore.messageKey(chatId, message.getId()), message);
            return message;
        }
        FirestoreSupport.await(messageCollection(chatId).document(message.getId()).set(message));
        return message;
    }

    public Optional<MessageDoc> findById(String chatId, String messageId) {
        if (storageMode.isLocal()) {
            return Optional.ofNullable(localDataStore.messages().get(localDataStore.messageKey(chatId, messageId)));
        }
        DocumentSnapshot snapshot = FirestoreSupport.await(messageCollection(chatId).document(messageId).get());
        return snapshot.exists() ? Optional.ofNullable(snapshot.toObject(MessageDoc.class)) : Optional.empty();
    }

    public List<MessageDoc> listRecent(String chatId, int limit) {
        return listOrdered(chatId, limit, null);
    }

    public List<MessageDoc> listBefore(String chatId, int limit, Date before) {
        return listOrdered(chatId, limit, before);
    }

    public void updateDelivered(String chatId, String messageId, String userId) {
        if (storageMode.isLocal()) {
            findById(chatId, messageId).ifPresent(message -> {
                if (message.getDeliveredTo() == null) {
                    message.setDeliveredTo(new ArrayList<>());
                }
                if (!message.getDeliveredTo().contains(userId)) {
                    message.getDeliveredTo().add(userId);
                }
                message.setDeliveredAt(new Date());
                if (message.getStatus() != com.privacychat.model.MessageStatus.READ) {
                    message.setStatus(com.privacychat.model.MessageStatus.DELIVERED);
                }
                createMessage(chatId, message);
            });
            return;
        }
        MessageDoc message = findById(chatId, messageId).orElse(null);
        if (message == null) {
            return;
        }
        if (message.getDeliveredTo() == null) {
            message.setDeliveredTo(new ArrayList<>());
        }
        if (!message.getDeliveredTo().contains(userId)) {
            message.getDeliveredTo().add(userId);
        }
        message.setDeliveredAt(new Date());
        if (message.getStatus() != com.privacychat.model.MessageStatus.READ) {
            message.setStatus(com.privacychat.model.MessageStatus.DELIVERED);
        }
        FirestoreSupport.await(messageCollection(chatId).document(messageId).set(message));
    }

    public void updateRead(String chatId, String messageId, String userId) {
        if (storageMode.isLocal()) {
            findById(chatId, messageId).ifPresent(message -> {
                if (message.getReadBy() == null) {
                    message.setReadBy(new ArrayList<>());
                }
                if (!message.getReadBy().contains(userId)) {
                    message.getReadBy().add(userId);
                }
                message.setReadAt(new Date());
                message.setStatus(com.privacychat.model.MessageStatus.READ);
                createMessage(chatId, message);
            });
            return;
        }
        MessageDoc message = findById(chatId, messageId).orElse(null);
        if (message == null) {
            return;
        }
        if (message.getReadBy() == null) {
            message.setReadBy(new ArrayList<>());
        }
        if (!message.getReadBy().contains(userId)) {
            message.getReadBy().add(userId);
        }
        message.setReadAt(new Date());
        message.setStatus(com.privacychat.model.MessageStatus.READ);
        FirestoreSupport.await(messageCollection(chatId).document(messageId).set(message));
    }

    public List<ReactionDoc> listReactions(String chatId, String messageId) {
        if (storageMode.isLocal()) {
            return localDataStore.reactions().values().stream()
                .filter(reaction -> chatId.equals(reaction.getChatId()))
                .filter(reaction -> messageId.equals(reaction.getMessageId()))
                .sorted(Comparator.comparing(ReactionDoc::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        }
        List<ReactionDoc> reactions = new ArrayList<>();
        Query query = messageCollection(chatId).document(messageId)
            .collection("reactions");
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            ReactionDoc reaction = snapshot.toObject(ReactionDoc.class);
            if (reaction != null) {
                reactions.add(reaction);
            }
        });
        reactions.sort(Comparator.comparing(ReactionDoc::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())));
        return reactions;
    }

    public ReactionDoc saveReaction(String chatId, String messageId, ReactionDoc reaction) {
        if (reaction.getId() == null || reaction.getId().isBlank()) {
            reaction.setId(UUID.randomUUID().toString());
        }
        reaction.setChatId(chatId);
        reaction.setMessageId(messageId);
        if (storageMode.isLocal()) {
            localDataStore.reactions().put(reaction.getId(), reaction);
            return reaction;
        }
        FirestoreSupport.await(messageCollection(chatId).document(messageId).collection("reactions").document(reaction.getId()).set(reaction));
        return reaction;
    }

    public Optional<ReactionDoc> findReactionByUserAndEmoji(String chatId, String messageId, String userId, String emoji) {
        if (storageMode.isLocal()) {
            return localDataStore.reactions().values().stream()
                .filter(reaction -> chatId.equals(reaction.getChatId()))
                .filter(reaction -> messageId.equals(reaction.getMessageId()))
                .filter(reaction -> userId.equals(reaction.getUserId()))
                .filter(reaction -> emoji.equals(reaction.getEmoji()))
                .findFirst();
        }
        List<ReactionDoc> reactions = new ArrayList<>();
        Query query = messageCollection(chatId).document(messageId)
            .collection("reactions")
            .whereEqualTo("userId", userId)
            .whereEqualTo("emoji", emoji)
            .limit(1);
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            ReactionDoc reaction = snapshot.toObject(ReactionDoc.class);
            if (reaction != null) {
                reactions.add(reaction);
            }
        });
        return reactions.stream().findFirst();
    }

    public void deleteReaction(String chatId, String messageId, String reactionId) {
        if (storageMode.isLocal()) {
            localDataStore.reactions().remove(reactionId);
            return;
        }
        FirestoreSupport.await(messageCollection(chatId).document(messageId).collection("reactions").document(reactionId).delete());
    }

    public void deleteMessage(String chatId, String messageId) {
        if (storageMode.isLocal()) {
            localDataStore.messages().remove(localDataStore.messageKey(chatId, messageId));
            localDataStore.reactions().entrySet().removeIf(entry ->
                chatId.equals(entry.getValue().getChatId()) && messageId.equals(entry.getValue().getMessageId())
            );
            return;
        }
        FirestoreSupport.await(messageCollection(chatId).document(messageId).collection("reactions").get()).forEach(snapshot ->
            FirestoreSupport.await(snapshot.getReference().delete())
        );
        FirestoreSupport.await(messageCollection(chatId).document(messageId).delete());
    }

    public void deleteAllMessages(String chatId) {
        if (storageMode.isLocal()) {
            List<String> keys = localDataStore.messages().entrySet().stream()
                .filter(entry -> chatId.equals(entry.getValue().getChatId()))
                .map(Map.Entry::getKey)
                .toList();
            for (String key : keys) {
                MessageDoc message = localDataStore.messages().get(key);
                if (message != null) {
                    deleteMessage(chatId, message.getId());
                }
            }
            return;
        }
        FirestoreSupport.await(messageCollection(chatId).get()).forEach(snapshot -> deleteMessage(chatId, snapshot.getId()));
    }

    public long countMessages() {
        if (storageMode.isLocal()) {
            return localDataStore.messages().size();
        }
        return FirestoreSupport.await(firestore.collectionGroup("messages").get()).size();
    }

    private List<MessageDoc> listOrdered(String chatId, int limit, Date before) {
        if (storageMode.isLocal()) {
            return localDataStore.messages().values().stream()
                .filter(message -> chatId.equals(message.getChatId()))
                .filter(message -> before == null || (message.getSentAt() != null && message.getSentAt().before(before)))
                .sorted(Comparator.comparing(MessageDoc::getSentAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(limit)
                .toList();
        }
        List<MessageDoc> messages = new ArrayList<>();
        if (before != null) {
            Query query = messageCollection(chatId)
                .whereLessThan("sentAt", before)
                .limit(limit);
            FirestoreSupport.await(query.get()).forEach(snapshot -> {
                MessageDoc message = snapshot.toObject(MessageDoc.class);
                if (message != null) {
                    messages.add(message);
                }
            });
            messages.sort(Comparator.comparing(MessageDoc::getSentAt, Comparator.nullsLast(Comparator.reverseOrder())));
            return messages;
        }
        Query query = messageCollection(chatId)
            .limit(limit);
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            MessageDoc message = snapshot.toObject(MessageDoc.class);
            if (message != null) {
                messages.add(message);
            }
        });
        messages.sort(Comparator.comparing(MessageDoc::getSentAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return messages;
    }

    private com.google.cloud.firestore.CollectionReference messageCollection(String chatId) {
        return firestore.collection("chats").document(chatId).collection("messages");
    }
}
