package com.privacychat.repository;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.privacychat.model.ActivityDoc;
import java.util.ArrayList;
import java.util.Date;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class ActivityRepository {

    private final Firestore firestore;
    private final LocalDataStore localDataStore;
    private final StorageMode storageMode;

    public ActivityRepository(Firestore firestore, LocalDataStore localDataStore, StorageMode storageMode) {
        this.firestore = firestore;
        this.localDataStore = localDataStore;
        this.storageMode = storageMode;
    }

    public ActivityDoc log(String type, String actorId, String targetId, String chatId, String summary) {
        ActivityDoc activity = ActivityDoc.builder()
            .id(UUID.randomUUID().toString())
            .type(type)
            .actorId(actorId)
            .targetId(targetId)
            .chatId(chatId)
            .summary(summary)
            .createdAt(new Date())
            .build();
        if (storageMode.isLocal()) {
            localDataStore.activity().put(activity.getId(), activity);
            return activity;
        }
        FirestoreSupport.await(firestore.collection("activity").document(activity.getId()).set(activity));
        return activity;
    }

    public List<ActivityDoc> latest(int limit) {
        if (storageMode.isLocal()) {
            return localDataStore.activity().values().stream()
                .sorted(Comparator.comparing(ActivityDoc::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(limit)
                .toList();
        }
        List<ActivityDoc> activities = new ArrayList<>();
        Query query = firestore.collection("activity").limit(limit);
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            ActivityDoc activity = snapshot.toObject(ActivityDoc.class);
            if (activity != null) {
                activities.add(activity);
            }
        });
        activities.sort(Comparator.comparing(ActivityDoc::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return activities;
    }

    public long countActivities() {
        if (storageMode.isLocal()) {
            return localDataStore.activity().size();
        }
        return FirestoreSupport.await(firestore.collection("activity").get()).size();
    }
}
