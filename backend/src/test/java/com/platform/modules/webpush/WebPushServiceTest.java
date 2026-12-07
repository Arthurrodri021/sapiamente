package com.platform.modules.webpush;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.modules.webpush.dto.WebPushSubscriptionRequest;
import com.platform.modules.webpush.entity.NotificationLog;
import com.platform.modules.webpush.entity.WebPushSubscription;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.interfaces.ECPublicKey;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebPushServiceTest {

    @Mock WebPushClient client;
    @Mock WebPushSubscriptionRepository subscriptionRepository;
    @Mock NotificationLogRepository notificationLogRepository;
    @Mock UserRepository userRepository;

    WebPushService service;
    final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new WebPushService(client, subscriptionRepository, notificationLogRepository,
            userRepository, new ObjectMapper());
    }

    private WebPushSubscription sub(String endpoint) {
        return WebPushSubscription.builder().id(UUID.randomUUID()).userId(userId)
            .endpoint(endpoint).p256dh("p").auth("a").build();
    }

    // ---------- send ----------

    @Test
    void send_withoutVapidKeys_isNoOp() {
        when(client.isEnabled()).thenReturn(false);

        boolean sent = service.send(userId, "TEST", "k", "t", "b", "/dashboard");

        assertThat(sent).isFalse();
        verifyNoInteractions(subscriptionRepository, notificationLogRepository);
    }

    @Test
    void send_alreadyLogged_isDeduplicated() throws Exception {
        when(client.isEnabled()).thenReturn(true);
        when(notificationLogRepository.existsByUserIdAndTypeAndDedupKey(userId, "STREAK_AT_RISK", "2026-11-02"))
            .thenReturn(true);

        boolean sent = service.send(userId, "STREAK_AT_RISK", "2026-11-02", "t", "b", "/dashboard");

        assertThat(sent).isFalse();
        verify(client, never()).deliver(any(), any());
        verify(notificationLogRepository, never()).save(any());
    }

    @Test
    void send_deliversToAllSubscriptions_andRecordsDedupLog() throws Exception {
        WebPushSubscription a = sub("https://fcm.googleapis.com/a");
        WebPushSubscription b = sub("https://updates.push.services.mozilla.com/b");
        when(client.isEnabled()).thenReturn(true);
        when(subscriptionRepository.findByUserId(userId)).thenReturn(List.of(a, b));
        when(client.deliver(any(), any())).thenReturn(201);

        boolean sent = service.send(userId, "DAILY_CHALLENGE", "2026-11-02", "Título", "Corpo", "/desafios");

        assertThat(sent).isTrue();
        verify(client, times(2)).deliver(any(), any());
        assertThat(a.getLastUsedAt()).isNotNull();
        ArgumentCaptor<NotificationLog> log = ArgumentCaptor.forClass(NotificationLog.class);
        verify(notificationLogRepository).save(log.capture());
        assertThat(log.getValue().getUserId()).isEqualTo(userId);
        assertThat(log.getValue().getType()).isEqualTo("DAILY_CHALLENGE");
        assertThat(log.getValue().getDedupKey()).isEqualTo("2026-11-02");
    }

    @Test
    void send_gone410_deletesSubscription_andDoesNotLog() throws Exception {
        WebPushSubscription expired = sub("https://fcm.googleapis.com/x");
        when(client.isEnabled()).thenReturn(true);
        when(subscriptionRepository.findByUserId(userId)).thenReturn(List.of(expired));
        when(client.deliver(eq(expired), any())).thenReturn(410);

        boolean sent = service.send(userId, "HEARTS_REFILLED", "123", "t", "b", "/trilha");

        assertThat(sent).isFalse();
        verify(subscriptionRepository).delete(expired);
        verify(notificationLogRepository, never()).save(any());
    }

    @Test
    void send_notFound404_alsoDeletesSubscription() throws Exception {
        WebPushSubscription expired = sub("https://fcm.googleapis.com/x");
        when(client.isEnabled()).thenReturn(true);
        when(subscriptionRepository.findByUserId(userId)).thenReturn(List.of(expired));
        when(client.deliver(eq(expired), any())).thenReturn(404);

        service.send(userId, "TEST", null, "t", "b", "/dashboard");

        verify(subscriptionRepository).delete(expired);
    }

    @Test
    void send_oneFailingBrowser_doesNotStopTheOthers() throws Exception {
        WebPushSubscription broken = sub("https://fcm.googleapis.com/broken");
        WebPushSubscription ok = sub("https://fcm.googleapis.com/ok");
        when(client.isEnabled()).thenReturn(true);
        when(subscriptionRepository.findByUserId(userId)).thenReturn(List.of(broken, ok));
        when(client.deliver(eq(broken), any())).thenThrow(new IOException("timeout"));
        when(client.deliver(eq(ok), any())).thenReturn(201);

        assertThat(service.send(userId, "TEST", null, "t", "b", "/dashboard")).isTrue();
        verify(subscriptionRepository, never()).delete(any());
        verify(notificationLogRepository, never()).save(any());  // dedupKey null => sem log
    }

    @Test
    void send_logRace_isSwallowed() throws Exception {
        when(client.isEnabled()).thenReturn(true);
        when(subscriptionRepository.findByUserId(userId)).thenReturn(List.of(sub("https://fcm.googleapis.com/a")));
        when(client.deliver(any(), any())).thenReturn(201);
        when(notificationLogRepository.save(any())).thenThrow(new DataIntegrityViolationException("dup"));

        assertThat(service.send(userId, "TEST", "k", "t", "b", "/dashboard")).isTrue();
    }

    @Test
    void send_withoutSubscriptions_returnsFalse() throws Exception {
        when(client.isEnabled()).thenReturn(true);
        when(subscriptionRepository.findByUserId(userId)).thenReturn(List.of());

        assertThat(service.send(userId, "TEST", "k", "t", "b", "/dashboard")).isFalse();
        verify(client, never()).deliver(any(), any());
    }

    @Test
    void buildPayload_truncatesAndBlocksExternalUrls() {
        String json = new String(service.buildPayload("TEST", "x".repeat(500), "corpo", "https://evil.com"),
            StandardCharsets.UTF_8);

        assertThat(json).contains("\"url\":\"/dashboard\"").contains("\"tag\":\"TEST\"")
            .contains("\"title\":\"" + "x".repeat(WebPushService.MAX_TITLE_LENGTH) + "\"");
        assertThat(new String(service.buildPayload("T", "t", "b", "//evil.com"), StandardCharsets.UTF_8))
            .contains("\"url\":\"/dashboard\"");
    }

    // ---------- subscribe / unsubscribe ----------

    private User user() {
        User u = new User();
        u.setId(userId);
        u.setEmail("ana@x.com");
        return u;
    }

    private WebPushSubscriptionRequest validRequest(String endpoint) {
        KeyPair browser = WebPushCrypto.generateKeyPair();
        String p256dh = WebPushCrypto.b64url(WebPushCrypto.encodePublicKey((ECPublicKey) browser.getPublic()));
        String auth = WebPushCrypto.b64url(new byte[16]);
        return new WebPushSubscriptionRequest(endpoint, new WebPushSubscriptionRequest.Keys(p256dh, auth));
    }

    @Test
    void subscribe_upsertsByEndpoint_movingToCurrentUser() {
        String endpoint = "https://fcm.googleapis.com/fcm/send/abc";
        WebPushSubscription existing = WebPushSubscription.builder().endpoint(endpoint)
            .userId(UUID.randomUUID()).p256dh("old").auth("old").build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(client.isAllowedEndpoint(endpoint)).thenReturn(true);
        when(subscriptionRepository.findByEndpoint(endpoint)).thenReturn(Optional.of(existing));

        service.subscribe("ana@x.com", validRequest(endpoint), "Mozilla/5.0");

        verify(subscriptionRepository).save(existing);
        assertThat(existing.getUserId()).isEqualTo(userId);
        assertThat(existing.getP256dh()).isNotEqualTo("old");
        assertThat(existing.getUserAgent()).isEqualTo("Mozilla/5.0");
    }

    @Test
    void subscribe_unknownPushService_isRejected() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(client.isAllowedEndpoint(any())).thenReturn(false);

        assertThatThrownBy(() -> service.subscribe("ana@x.com", validRequest("https://evil.com/x"), null))
            .isInstanceOf(BusinessException.class);
        verify(subscriptionRepository, never()).save(any());
    }

    @Test
    void subscribe_invalidKeys_isRejected() {
        String endpoint = "https://fcm.googleapis.com/x";
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(client.isAllowedEndpoint(endpoint)).thenReturn(true);

        assertThatThrownBy(() -> service.subscribe("ana@x.com",
            new WebPushSubscriptionRequest(endpoint, new WebPushSubscriptionRequest.Keys("abc", "def")), null))
            .isInstanceOf(BusinessException.class);
        verify(subscriptionRepository, never()).save(any());
    }

    @Test
    void unsubscribe_onlyRemovesOwnSubscription() {
        WebPushSubscription mine = sub("https://fcm.googleapis.com/mine");
        WebPushSubscription other = WebPushSubscription.builder().userId(UUID.randomUUID())
            .endpoint("https://fcm.googleapis.com/other").build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user()));
        when(subscriptionRepository.findByEndpoint(mine.getEndpoint())).thenReturn(Optional.of(mine));
        when(subscriptionRepository.findByEndpoint(other.getEndpoint())).thenReturn(Optional.of(other));

        service.unsubscribe("ana@x.com", mine.getEndpoint());
        service.unsubscribe("ana@x.com", other.getEndpoint());

        verify(subscriptionRepository).delete(mine);
        verify(subscriptionRepository, never()).delete(other);
    }
}
