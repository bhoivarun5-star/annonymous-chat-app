package com.privacychat.repository;

import com.privacychat.model.ActivityDoc;
import com.privacychat.model.BlockDoc;
import com.privacychat.model.ChatDoc;
import com.privacychat.model.ChatRequestDoc;
import com.privacychat.model.MessageDoc;
import com.privacychat.model.ReactionDoc;
import com.privacychat.model.ReportDoc;
import com.privacychat.model.UserDoc;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

@Component
public class LocalDataStore {

    private final ConcurrentMap<String, UserDoc> users = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ChatDoc> chats = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ChatRequestDoc> chatRequests = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, BlockDoc> blocks = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ReportDoc> reports = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ActivityDoc> activity = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, MessageDoc> messages = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, ReactionDoc> reactions = new ConcurrentHashMap<>();

    public ConcurrentMap<String, UserDoc> users() {
        return users;
    }

    public ConcurrentMap<String, ChatDoc> chats() {
        return chats;
    }

    public ConcurrentMap<String, ChatRequestDoc> chatRequests() {
        return chatRequests;
    }

    public ConcurrentMap<String, BlockDoc> blocks() {
        return blocks;
    }

    public ConcurrentMap<String, ReportDoc> reports() {
        return reports;
    }

    public ConcurrentMap<String, ActivityDoc> activity() {
        return activity;
    }

    public ConcurrentMap<String, MessageDoc> messages() {
        return messages;
    }

    public ConcurrentMap<String, ReactionDoc> reactions() {
        return reactions;
    }

    public String messageKey(String chatId, String messageId) {
        return chatId + ":" + messageId;
    }
}
