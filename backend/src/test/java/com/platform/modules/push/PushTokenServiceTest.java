package com.platform.modules.push;

import com.platform.modules.push.dto.RegisterPushTokenRequest;
import com.platform.modules.push.entity.PushToken;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PushTokenServiceTest {

    @Mock PushTokenRepository pushTokenRepository;
    @Mock UserRepository userRepository;

    private final UUID userId = UUID.randomUUID();

    private PushTokenService service() {
        return new PushTokenService(pushTokenRepository, userRepository);
    }

    private void mockUser() {
        User user = User.builder().id(userId).email("ana@x.com").name("Ana").passwordHash("h").build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
    }

    @Test
    void register_newToken_persistsForUser() {
        mockUser();
        when(pushTokenRepository.findByToken("fcm-abc")).thenReturn(Optional.empty());

        service().register("ana@x.com", new RegisterPushTokenRequest("fcm-abc", "android", "dev-1"));

        ArgumentCaptor<PushToken> captor = ArgumentCaptor.forClass(PushToken.class);
        verify(pushTokenRepository).save(captor.capture());
        PushToken saved = captor.getValue();
        assertThat(saved.getToken()).isEqualTo("fcm-abc");
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getPlatform()).isEqualTo("ANDROID"); // normalizado
        assertThat(saved.getDeviceId()).isEqualTo("dev-1");
        assertThat(saved.getLastSeenAt()).isNotNull();
    }

    @Test
    void register_existingToken_isUpsert_migratesToNewUser() {
        mockUser();
        PushToken existing = PushToken.builder()
            .id(UUID.randomUUID()).token("fcm-abc").userId(UUID.randomUUID()).platform("IOS").build();
        when(pushTokenRepository.findByToken("fcm-abc")).thenReturn(Optional.of(existing));

        service().register("ana@x.com", new RegisterPushTokenRequest("fcm-abc", "ANDROID", null));

        // Reusa a MESMA linha (mesmo id) e migra o dono/plataforma — não cria duplicata.
        ArgumentCaptor<PushToken> captor = ArgumentCaptor.forClass(PushToken.class);
        verify(pushTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(existing.getId());
        assertThat(captor.getValue().getUserId()).isEqualTo(userId);
        assertThat(captor.getValue().getPlatform()).isEqualTo("ANDROID");
    }

    @Test
    void register_unknownPlatform_fallsBackToAndroid() {
        mockUser();
        when(pushTokenRepository.findByToken(any())).thenReturn(Optional.empty());

        service().register("ana@x.com", new RegisterPushTokenRequest("t", "windows-phone", null));

        ArgumentCaptor<PushToken> captor = ArgumentCaptor.forClass(PushToken.class);
        verify(pushTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getPlatform()).isEqualTo("ANDROID");
    }

    @Test
    void register_iosPlatform_isKept() {
        mockUser();
        when(pushTokenRepository.findByToken(any())).thenReturn(Optional.empty());

        service().register("ana@x.com", new RegisterPushTokenRequest("t", "ios", null));

        ArgumentCaptor<PushToken> captor = ArgumentCaptor.forClass(PushToken.class);
        verify(pushTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getPlatform()).isEqualTo("IOS");
    }

    @Test
    void register_userNotFound_throwsAndSavesNothing() {
        when(userRepository.findByEmail("x@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().register("x@x.com",
            new RegisterPushTokenRequest("t", "ANDROID", null)))
            .isInstanceOf(BusinessException.class);

        verify(pushTokenRepository, never()).save(any());
    }
}
