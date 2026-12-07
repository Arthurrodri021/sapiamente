package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminPowerUpDtos.*;
import com.platform.modules.powerup.entity.PowerUp;
import com.platform.modules.powerup.repository.PowerUpRepository;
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

@ExtendWith(MockitoExtension.class)
class AdminPowerUpServiceTest {

    @Mock PowerUpRepository powerUpRepository;
    @InjectMocks AdminPowerUpService service;

    private CreatePowerUpRequest createReq(String code, String rarity) {
        return new CreatePowerUpRequest(code, "Nome", "desc", "bolt", rarity, 100, false, true, 1);
    }

    @Test
    void criaNormalizandoCodigo() {
        when(powerUpRepository.existsById("skip_question")).thenReturn(false);
        var resp = service.create(createReq("Skip_Question", "COMMON"));
        assertThat(resp.code()).isEqualTo("skip_question");
        assertThat(resp.rarity()).isEqualTo("COMMON");
        verify(powerUpRepository).save(any(PowerUp.class));
    }

    @Test
    void criarComCodigoDuplicadoDa409() {
        when(powerUpRepository.existsById("skip_question")).thenReturn(true);
        assertThatThrownBy(() -> service.create(createReq("skip_question", "COMMON")))
            .isInstanceOf(BusinessException.class);
        verify(powerUpRepository, never()).save(any());
    }

    @Test
    void raridadeInvalidaDa400() {
        when(powerUpRepository.existsById(any())).thenReturn(false);
        assertThatThrownBy(() -> service.create(createReq("x", "LENDARIO")))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void editaPowerUpExistente() {
        PowerUp p = new PowerUp();
        p.setCode("skip_question");
        when(powerUpRepository.findById("skip_question")).thenReturn(Optional.of(p));
        var req = new UpdatePowerUpRequest("Novo nome", "nova", "star", "RARE", 40, true, false, 3);
        var resp = service.update("skip_question", req);
        assertThat(resp.name()).isEqualTo("Novo nome");
        assertThat(resp.rarity()).isEqualTo("RARE");
        assertThat(resp.weight()).isEqualTo(40);
        assertThat(resp.freeOnly()).isTrue();
        assertThat(resp.active()).isFalse();
    }

    @Test
    void editarInexistenteDa404() {
        when(powerUpRepository.findById("nope")).thenReturn(Optional.empty());
        var req = new UpdatePowerUpRequest("x", null, null, "COMMON", 1, false, true, 0);
        assertThatThrownBy(() -> service.update("nope", req)).isInstanceOf(BusinessException.class);
    }

    @Test
    void alternaAtivo() {
        PowerUp p = new PowerUp();
        p.setCode("skip_question");
        p.setActive(true);
        when(powerUpRepository.findById("skip_question")).thenReturn(Optional.of(p));
        var resp = service.setActive("skip_question", false);
        assertThat(resp.active()).isFalse();
    }

    @Test
    void removeExistente() {
        PowerUp p = new PowerUp();
        p.setCode("skip_question");
        when(powerUpRepository.findById("skip_question")).thenReturn(Optional.of(p));
        service.delete("skip_question");
        verify(powerUpRepository).delete(p);
    }
}
