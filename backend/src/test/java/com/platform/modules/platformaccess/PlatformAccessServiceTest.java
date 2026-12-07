package com.platform.modules.platformaccess;

import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlatformAccessServiceTest {

    @Mock UserPlatformAccessRepository repository;
    @Mock UserRepository userRepository;
    @InjectMocks PlatformAccessService service;

    private final UUID userId = UUID.randomUUID();
    private final User user = User.builder().id(userId).email("ana@x.com").build();

    @Test
    void firstAccess_createsRow() {
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(repository.findByUserIdAndPlatform(userId, ClientPlatform.APP)).thenReturn(Optional.empty());

        service.record("ana@x.com", ClientPlatform.APP);

        ArgumentCaptor<UserPlatformAccess> captor = ArgumentCaptor.forClass(UserPlatformAccess.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(userId);
        assertThat(captor.getValue().getPlatform()).isEqualTo(ClientPlatform.APP);
    }

    @Test
    void repeatedAccessWithinThrottle_writesOnce_butOtherPlatformStillRecorded() {
        UserPlatformAccess existing = UserPlatformAccess.builder().userId(userId)
            .platform(ClientPlatform.WEB_MOBILE).lastSeenAt(Instant.EPOCH).build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(repository.findByUserIdAndPlatform(userId, ClientPlatform.WEB_MOBILE)).thenReturn(Optional.of(existing));
        when(repository.findByUserIdAndPlatform(userId, ClientPlatform.WEB_DESKTOP)).thenReturn(Optional.empty());

        service.record("ana@x.com", ClientPlatform.WEB_MOBILE);
        service.record("ana@x.com", ClientPlatform.WEB_MOBILE);
        service.record("ana@x.com", ClientPlatform.WEB_DESKTOP);

        verify(repository, times(2)).save(any());
        assertThat(existing.getLastSeenAt()).isAfter(Instant.EPOCH);
    }

    @Test
    void databaseFailure_neverPropagates() {
        when(userRepository.findByEmail("ana@x.com")).thenThrow(new RuntimeException("db down"));

        assertThatCode(() -> service.record("ana@x.com", ClientPlatform.APP)).doesNotThrowAnyException();
    }
}
