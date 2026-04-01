package com.privacychat.repository;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.privacychat.model.UserDoc;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private final Firestore firestore;
    private final LocalDataStore localDataStore;
    private final StorageMode storageMode;

    public UserRepository(Firestore firestore, LocalDataStore localDataStore, StorageMode storageMode) {
        this.firestore = firestore;
        this.localDataStore = localDataStore;
        this.storageMode = storageMode;
    }

    public UserDoc save(UserDoc user) {
        if (storageMode.isLocal()) {
            localDataStore.users().put(user.getId(), user);
            return user;
        }
        FirestoreSupport.await(firestore.collection("users").document(user.getId()).set(user));
        return user;
    }

    public Optional<UserDoc> findById(String id) {
        if (storageMode.isLocal()) {
            return Optional.ofNullable(localDataStore.users().get(id));
        }
        DocumentSnapshot snapshot = FirestoreSupport.await(firestore.collection("users").document(id).get());
        return snapshot.exists() ? Optional.ofNullable(snapshot.toObject(UserDoc.class)) : Optional.empty();
    }

    public Optional<UserDoc> findByEmail(String email) {
        if (storageMode.isLocal()) {
            return localDataStore.users().values().stream()
                .filter(user -> email != null && email.equals(user.getEmail()))
                .findFirst();
        }
        List<UserDoc> users = querySingle("email", email);
        return users.stream().findFirst();
    }

    public Optional<UserDoc> findByUsername(String username) {
        if (storageMode.isLocal()) {
            return localDataStore.users().values().stream()
                .filter(user -> username != null && username.equals(user.getUsername()))
                .findFirst();
        }
        List<UserDoc> users = querySingle("username", username);
        return users.stream().findFirst();
    }

    public boolean existsByUsername(String username) {
        return findByUsername(username).isPresent();
    }

    public List<UserDoc> listDiscoverableUsers(String excludeUserId) {
        if (storageMode.isLocal()) {
            return localDataStore.users().values().stream()
                .filter(user -> Boolean.TRUE.equals(user.getDiscoverable()))
                .filter(user -> !user.getId().equals(excludeUserId))
                .toList();
        }
        Query query = firestore.collection("users").whereEqualTo("discoverable", true);
        List<UserDoc> users = new ArrayList<>();
        FirestoreSupport.await(query.get()).forEach(document -> {
            UserDoc user = document.toObject(UserDoc.class);
            if (user != null && !user.getId().equals(excludeUserId)) {
                users.add(user);
            }
        });
        return users;
    }

    public List<UserDoc> findByIds(List<String> userIds) {
        List<UserDoc> users = new ArrayList<>();
        for (String userId : userIds) {
            findById(userId).ifPresent(users::add);
        }
        return users;
    }

    public void updateLocation(String userId, Double latitude, Double longitude, Boolean discoverable) {
        if (storageMode.isLocal()) {
            findById(userId).ifPresent(user -> {
                user.setLatitude(latitude);
                user.setLongitude(longitude);
                user.setDiscoverable(discoverable);
                user.setLocationUpdatedAt(new java.util.Date());
                user.setUpdatedAt(new java.util.Date());
                save(user);
            });
            return;
        }
        firestore.collection("users").document(userId).update(
            "latitude", latitude,
            "longitude", longitude,
            "discoverable", discoverable,
            "locationUpdatedAt", new java.util.Date(),
            "updatedAt", new java.util.Date()
        );
    }

    public void updateProfile(String userId, String username, String bio, String avatarUrl, Boolean discoverable) {
        if (storageMode.isLocal()) {
            findById(userId).ifPresent(user -> {
                user.setUsername(username);
                user.setBio(bio);
                user.setAvatarUrl(avatarUrl);
                user.setDiscoverable(discoverable);
                user.setUpdatedAt(new java.util.Date());
                save(user);
            });
            return;
        }
        firestore.collection("users").document(userId).update(
            "username", username,
            "bio", bio,
            "avatarUrl", avatarUrl,
            "discoverable", discoverable,
            "updatedAt", new java.util.Date()
        );
    }

    public void markOnline(String userId, boolean online) {
        findById(userId).ifPresent(user -> {
            user.setOnline(online);
            user.setPresenceState(online ? com.privacychat.model.PresenceState.ONLINE : com.privacychat.model.PresenceState.OFFLINE);
            user.setLastSeenAt(new java.util.Date());
            user.setUpdatedAt(new java.util.Date());
            save(user);
        });
    }

    public long countUsers() {
        if (storageMode.isLocal()) {
            return localDataStore.users().size();
        }
        return FirestoreSupport.await(firestore.collection("users").get()).size();
    }

    public long countOnlineUsers() {
        if (storageMode.isLocal()) {
            return localDataStore.users().values().stream()
                .filter(user -> Boolean.TRUE.equals(user.getOnline()))
                .count();
        }
        return FirestoreSupport.await(firestore.collection("users").whereEqualTo("online", true).get()).size();
    }

    private List<UserDoc> querySingle(String field, String value) {
        List<UserDoc> users = new ArrayList<>();
        FirestoreSupport.await(
            firestore.collection("users")
                .whereEqualTo(field, value)
                .limit(1)
                .get()
        ).forEach(snapshot -> {
            UserDoc user = snapshot.toObject(UserDoc.class);
            if (user != null) {
                users.add(user);
            }
        });
        return users;
    }
}
