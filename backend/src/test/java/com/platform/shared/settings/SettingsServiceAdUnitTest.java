package com.platform.shared.settings;

import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** IDs de bloco do AdMob editados no admin: só aceita o formato ca-app-pub-…/…. */
@ExtendWith(MockitoExtension.class)
class SettingsServiceAdUnitTest {

    @Mock AppSettingRepository repository;
    @InjectMocks SettingsService settingsService;

    private AppSetting unitSetting() {
        AppSetting s = new AppSetting();
        s.setKey(SettingKeys.ADS_APP_UNIT_BANNER_HOME);
        s.setValue("ca-app-pub-5142653450969334/8150048135");
        s.setValueType("STRING");
        when(repository.findById(SettingKeys.ADS_APP_UNIT_BANNER_HOME)).thenReturn(Optional.of(s));
        return s;
    }

    @Test
    void update_validAdUnit_isSaved() {
        AppSetting s = unitSetting();

        settingsService.update(SettingKeys.ADS_APP_UNIT_BANNER_HOME, " ca-app-pub-3940256099942544/9214589741 ", "admin");

        assertThat(s.getValue()).isEqualTo("ca-app-pub-3940256099942544/9214589741");
        verify(repository).save(s);
    }

    @Test
    void update_appIdInsteadOfUnit_isRejected() {
        unitSetting();

        assertThatThrownBy(() -> settingsService.update(
            SettingKeys.ADS_APP_UNIT_BANNER_HOME, "ca-app-pub-5142653450969334~5407214190", "admin"))
            .isInstanceOf(BusinessException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void update_garbage_isRejected() {
        unitSetting();

        assertThatThrownBy(() -> settingsService.update(SettingKeys.ADS_APP_UNIT_BANNER_HOME, "8150048135", "admin"))
            .isInstanceOf(BusinessException.class);
        verify(repository, never()).save(any());
    }
}
