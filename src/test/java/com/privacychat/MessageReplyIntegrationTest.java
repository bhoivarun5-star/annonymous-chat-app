package com.privacychat;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.privacychat.dto.app.AppBootstrapResponse;
import com.privacychat.dto.auth.AuthResponse;
import com.privacychat.dto.chat.ChatDetailResponse;
import com.privacychat.dto.chat.ChatRequestResponse;
import com.privacychat.dto.message.MessageResponse;
import com.privacychat.dto.nearby.NearbyUserResponse;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MessageReplyIntegrationTest {

    private static final String PASSWORD = "Passw0rd!1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void replyFlowPersistsReplyContextAndFiltersProcessedRequests() throws Exception {
        String suffix = Long.toString(System.currentTimeMillis(), 36);
        AuthResponse alice = register("alice-" + suffix + "@example.com", "alice-" + suffix);
        AuthResponse bob = register("bob-" + suffix + "@example.com", "bob-" + suffix);

        ChatRequestResponse request = postJson(
            "/api/chat-requests",
            Map.of("receiverId", bob.user().id(), "message", "Hello Bob"),
            alice.token(),
            ChatRequestResponse.class
        );

        List<ChatRequestResponse> incomingBeforeAccept = getList("/api/chat-requests/incoming", bob.token(), ChatRequestResponse.class);
        Assertions.assertThat(incomingBeforeAccept)
            .hasSize(1)
            .allMatch(item -> "pending".equals(item.status()));

        ChatDetailResponse chat = postEmpty("/api/chat-requests/" + request.id() + "/accept", bob.token(), ChatDetailResponse.class);

        List<ChatRequestResponse> incomingAfterAccept = getList("/api/chat-requests/incoming", bob.token(), ChatRequestResponse.class);
        Assertions.assertThat(incomingAfterAccept).isEmpty();

        MessageResponse firstMessage = postJson(
            "/api/chats/" + chat.id() + "/messages",
            Map.of("chatId", chat.id(), "content", "Hello Bob"),
            alice.token(),
            MessageResponse.class
        );

        MessageResponse reply = postJson(
            "/api/chats/" + chat.id() + "/messages",
            Map.of(
                "chatId", chat.id(),
                "content", "Replying now",
                "replyToMessageId", firstMessage.id()
            ),
            bob.token(),
            MessageResponse.class
        );

        Assertions.assertThat(reply.replyToMessageId()).isEqualTo(firstMessage.id());
        Assertions.assertThat(reply.replyToSenderUsername()).isEqualTo(alice.user().username());
        Assertions.assertThat(reply.replyToContent()).contains("Hello Bob");

        List<MessageResponse> messages = getList("/api/chats/" + chat.id() + "/messages", alice.token(), MessageResponse.class);
        Assertions.assertThat(messages)
            .extracting(MessageResponse::id)
            .contains(firstMessage.id(), reply.id());

        MessageResponse listedReply = messages.stream()
            .filter(message -> reply.id().equals(message.id()))
            .findFirst()
            .orElseThrow();
        Assertions.assertThat(listedReply.replyToMessageId()).isEqualTo(firstMessage.id());
        Assertions.assertThat(listedReply.replyToContent()).contains("Hello Bob");
        Assertions.assertThat(listedReply.reactions()).isEmpty();
    }

    @Test
    void nearbyRelationshipsExposeConnectedPendingAndAvailableStates() throws Exception {
        String suffix = Long.toString(System.currentTimeMillis(), 36);
        double latitude = 28.6139;
        double longitude = 77.2090;

        AuthResponse alice = registerAt("alice-nearby-" + suffix + "@example.com", "alice-nearby-" + suffix, latitude, longitude);
        AuthResponse bob = registerAt("bob-nearby-" + suffix + "@example.com", "bob-nearby-" + suffix, latitude, longitude);
        AuthResponse carol = registerAt("carol-nearby-" + suffix + "@example.com", "carol-nearby-" + suffix, latitude, longitude);
        AuthResponse dave = registerAt("dave-nearby-" + suffix + "@example.com", "dave-nearby-" + suffix, latitude, longitude);
        AuthResponse eve = registerAt("eve-nearby-" + suffix + "@example.com", "eve-nearby-" + suffix, latitude, longitude);

        ChatRequestResponse aliceToBob = postJson(
            "/api/chat-requests",
            Map.of("receiverId", bob.user().id(), "message", "Hello Bob"),
            alice.token(),
            ChatRequestResponse.class
        );
        postEmpty("/api/chat-requests/" + aliceToBob.id() + "/accept", bob.token(), ChatDetailResponse.class);

        ChatRequestResponse aliceToCarol = postJson(
            "/api/chat-requests",
            Map.of("receiverId", carol.user().id(), "message", "Hello Carol"),
            alice.token(),
            ChatRequestResponse.class
        );
        ChatRequestResponse daveToAlice = postJson(
            "/api/chat-requests",
            Map.of("receiverId", alice.user().id(), "message", "Hello Alice"),
            dave.token(),
            ChatRequestResponse.class
        );

        List<NearbyUserResponse> nearby = getList("/api/nearby?radiusKm=100", alice.token(), NearbyUserResponse.class);

        NearbyUserResponse bobEntry = nearby.stream()
            .filter(item -> bob.user().username().equals(item.username()))
            .findFirst()
            .orElseThrow();
        NearbyUserResponse carolEntry = nearby.stream()
            .filter(item -> carol.user().username().equals(item.username()))
            .findFirst()
            .orElseThrow();
        NearbyUserResponse daveEntry = nearby.stream()
            .filter(item -> dave.user().username().equals(item.username()))
            .findFirst()
            .orElseThrow();
        NearbyUserResponse eveEntry = nearby.stream()
            .filter(item -> eve.user().username().equals(item.username()))
            .findFirst()
            .orElseThrow();

        Assertions.assertThat(bobEntry.relationshipStatus()).isEqualTo("connected");
        Assertions.assertThat(bobEntry.directChatId()).isNotBlank();
        Assertions.assertThat(bobEntry.requestId()).isNull();

        Assertions.assertThat(carolEntry.relationshipStatus()).isEqualTo("pending_outgoing");
        Assertions.assertThat(carolEntry.directChatId()).isNull();
        Assertions.assertThat(carolEntry.requestId()).isEqualTo(aliceToCarol.id());

        Assertions.assertThat(daveEntry.relationshipStatus()).isEqualTo("pending_incoming");
        Assertions.assertThat(daveEntry.directChatId()).isNull();
        Assertions.assertThat(daveEntry.requestId()).isEqualTo(daveToAlice.id());

        Assertions.assertThat(eveEntry.relationshipStatus()).isEqualTo("available");
        Assertions.assertThat(eveEntry.directChatId()).isNull();
        Assertions.assertThat(eveEntry.requestId()).isNull();
    }

    @Test
    void bootstrapEndpointAggregatesAppStateForMobileClients() throws Exception {
        String suffix = Long.toString(System.currentTimeMillis(), 36);
        double latitude = 28.6139;
        double longitude = 77.2090;

        AuthResponse alice = registerAt("alice-bootstrap-" + suffix + "@example.com", "alice-bootstrap-" + suffix, latitude, longitude);
        AuthResponse bob = registerAt("bob-bootstrap-" + suffix + "@example.com", "bob-bootstrap-" + suffix, latitude, longitude);

        ChatRequestResponse request = postJson(
            "/api/chat-requests",
            Map.of("receiverId", bob.user().id(), "message", "Hello Bob"),
            alice.token(),
            ChatRequestResponse.class
        );
        ChatDetailResponse chat = postEmpty("/api/chat-requests/" + request.id() + "/accept", bob.token(), ChatDetailResponse.class);

        postJson(
            "/api/chats/" + chat.id() + "/messages",
            Map.of(
                "chatId", chat.id(),
                "content", "Welcome to VeilChat"
            ),
            bob.token(),
            MessageResponse.class
        );

        AppBootstrapResponse bootstrap = getJson("/api/app/bootstrap?radiusKm=100", alice.token(), AppBootstrapResponse.class);

        Assertions.assertThat(bootstrap.user().id()).isEqualTo(alice.user().id());
        Assertions.assertThat(bootstrap.user().username()).isEqualTo(alice.user().username());
        Assertions.assertThat(bootstrap.chats()).hasSize(1);
        Assertions.assertThat(bootstrap.unreadMessageCount()).isGreaterThan(0L);
        Assertions.assertThat(bootstrap.pendingRequestCount()).isZero();
        Assertions.assertThat(bootstrap.serverTime()).isNotNull();
        Assertions.assertThat(bootstrap.nearbyError()).isBlank();

        NearbyUserResponse bobEntry = bootstrap.nearbyUsers().stream()
            .filter(item -> bob.user().username().equals(item.username()))
            .findFirst()
            .orElseThrow();

        Assertions.assertThat(bobEntry.relationshipStatus()).isEqualTo("connected");
        Assertions.assertThat(bobEntry.directChatId()).isEqualTo(chat.id());
        Assertions.assertThat(bobEntry.requestId()).isNull();
    }

    private AuthResponse register(String email, String username) throws Exception {
        return postJson(
            "/api/auth/register",
            Map.of(
                "email", email,
                "username", username,
                "password", PASSWORD,
                "discoverable", true
            ),
            null,
            AuthResponse.class
        );
    }

    private AuthResponse registerAt(String email, String username, double latitude, double longitude) throws Exception {
        return postJson(
            "/api/auth/register",
            Map.of(
                "email", email,
                "username", username,
                "password", PASSWORD,
                "latitude", latitude,
                "longitude", longitude,
                "discoverable", true
            ),
            null,
            AuthResponse.class
        );
    }

    private <T> T postJson(String path, Object body, String token, Class<T> responseType) throws Exception {
        MockHttpServletRequestBuilder builder = post(path)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body));
        applyToken(builder, token);
        MvcResult result = mockMvc.perform(builder)
            .andExpect(status().isOk())
            .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), responseType);
    }

    private <T> T postEmpty(String path, String token, Class<T> responseType) throws Exception {
        MockHttpServletRequestBuilder builder = post(path);
        applyToken(builder, token);
        MvcResult result = mockMvc.perform(builder)
            .andExpect(status().isOk())
            .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), responseType);
    }

    private <T> List<T> getList(String path, String token, Class<T> elementType) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        applyToken(builder, token);
        MvcResult result = mockMvc.perform(builder)
            .andExpect(status().isOk())
            .andReturn();
        JavaType listType = objectMapper.getTypeFactory().constructCollectionType(List.class, elementType);
        return objectMapper.readValue(result.getResponse().getContentAsString(), listType);
    }

    private <T> T getJson(String path, String token, Class<T> responseType) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        applyToken(builder, token);
        MvcResult result = mockMvc.perform(builder)
            .andExpect(status().isOk())
            .andReturn();
        return objectMapper.readValue(result.getResponse().getContentAsString(), responseType);
    }

    private void applyToken(MockHttpServletRequestBuilder builder, String token) {
        if (token != null && !token.isBlank()) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
    }
}
