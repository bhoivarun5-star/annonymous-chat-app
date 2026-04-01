package com.privacychat.repository;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.privacychat.model.BlockDoc;
import com.privacychat.model.ReportDoc;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Comparator;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class ModerationRepository {

    private final Firestore firestore;
    private final LocalDataStore localDataStore;
    private final StorageMode storageMode;

    public ModerationRepository(Firestore firestore, LocalDataStore localDataStore, StorageMode storageMode) {
        this.firestore = firestore;
        this.localDataStore = localDataStore;
        this.storageMode = storageMode;
    }

    public BlockDoc block(String blockerId, String blockedId) {
        BlockDoc block = BlockDoc.builder()
            .id(UUID.randomUUID().toString())
            .blockerId(blockerId)
            .blockedId(blockedId)
            .createdAt(new Date())
            .build();
        if (storageMode.isLocal()) {
            localDataStore.blocks().put(block.getId(), block);
            return block;
        }
        FirestoreSupport.await(firestore.collection("blocks").document(block.getId()).set(block));
        return block;
    }

    public void unblock(String blockerId, String blockedId) {
        if (storageMode.isLocal()) {
            findBlock(blockerId, blockedId).ifPresent(block -> localDataStore.blocks().remove(block.getId()));
            return;
        }
        findBlock(blockerId, blockedId).ifPresent(block ->
            FirestoreSupport.await(firestore.collection("blocks").document(block.getId()).delete())
        );
    }

    public Optional<BlockDoc> findBlock(String blockerId, String blockedId) {
        if (storageMode.isLocal()) {
            return localDataStore.blocks().values().stream()
                .filter(block -> blockerId != null && blockerId.equals(block.getBlockerId()))
                .filter(block -> blockedId != null && blockedId.equals(block.getBlockedId()))
                .findFirst();
        }
        List<BlockDoc> blocks = new ArrayList<>();
        Query query = firestore.collection("blocks")
            .whereEqualTo("blockerId", blockerId)
            .limit(25);
        FirestoreSupport.await(query.get()).forEach(snapshot -> {
            BlockDoc block = snapshot.toObject(BlockDoc.class);
            if (block != null && blockedId != null && blockedId.equals(block.getBlockedId())) {
                blocks.add(block);
            }
        });
        return blocks.stream().findFirst();
    }

    public boolean isBlockedEitherWay(String userA, String userB) {
        return findBlock(userA, userB).isPresent() || findBlock(userB, userA).isPresent();
    }

    public ReportDoc report(String reporterId, String targetId, String reason) {
        ReportDoc report = ReportDoc.builder()
            .id(UUID.randomUUID().toString())
            .reporterId(reporterId)
            .targetId(targetId)
            .reason(reason)
            .createdAt(new Date())
            .build();
        if (storageMode.isLocal()) {
            localDataStore.reports().put(report.getId(), report);
            return report;
        }
        FirestoreSupport.await(firestore.collection("reports").document(report.getId()).set(report));
        return report;
    }
}
