package com.platform.modules.rewards;

import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActivityDayServiceTest {

    @Mock UserActivityDayRepository repository;
    @Mock UserRepository userRepository;
    @Mock SettingsService settingsService;
    @InjectMocks ActivityDayService service;

    private static final ZoneId BR = ZoneId.of("America/Sao_Paulo");

    @Test
    void record_writesOncePerDay() {
        User user = User.builder().id(UUID.randomUUID()).email("ana@x.com").build();
        when(settingsService.getZone()).thenReturn(BR);
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));

        service.record("ana@x.com");
        service.record("ana@x.com");

        verify(repository, times(1)).insertIfAbsent(user.getId(), LocalDate.now(BR));
    }

    @Test
    void record_neverThrows() {
        when(settingsService.getZone()).thenReturn(BR);
        when(userRepository.findByEmail(any())).thenThrow(new RuntimeException("db down"));

        service.record("ana@x.com"); // não propaga
    }
}
