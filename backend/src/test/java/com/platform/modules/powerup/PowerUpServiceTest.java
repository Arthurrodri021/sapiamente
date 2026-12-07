package com.platform.modules.powerup;

import com.platform.modules.powerup.dto.PowerUpGrantDto;
import com.platform.modules.powerup.entity.PowerUp;
import com.platform.modules.powerup.entity.PowerUpGrant;
import com.platform.modules.powerup.entity.UserPowerUp;
import com.platform.modules.powerup.entity.UserTrilhaLevel;
import com.platform.modules.powerup.repository.PowerUpGrantRepository;
import com.platform.modules.powerup.repository.PowerUpRepository;
import com.platform.modules.powerup.repository.UserPowerUpRepository;
import com.platform.modules.powerup.repository.UserTrilhaLevelRepository;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PowerUpServiceTest {

    @Mock PowerUpRepository powerUpRepository;
    @Mock UserPowerUpRepository userPowerUpRepository;
    @Mock UserTrilhaLevelRepository trilhaLevelRepository;
    @Mock PowerUpGrantRepository grantRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock UserRepository userRepository;

    private PowerUpService service;

    private final UUID userId = UUID.randomUUID();
    private User user;
    private UserProgress progress;

    @BeforeEach
    void setUp() {
        service = new PowerUpService(powerUpRepository, userPowerUpRepository, trilhaLevelRepository,
            grantRepository, userProgressRepository, userRepository);
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        progress = UserProgress.builder().user(user).trilhaLevel(1).trilhaCorrect(0).build();
    }

    private PowerUp powerUp(String code, boolean freeOnly) {
        PowerUp p = new PowerUp();
        p.setCode(code);
        p.setName(code);
        p.setWeight(100);
        p.setFreeOnly(freeOnly);
        p.setActive(true);
        return p;
    }

    @Test
    void acertoSemSubirNivelNaoConcedePowerUp() {
        UserTrilhaLevel t = new UserTrilhaLevel(userId, "Matemática");
        t.setLevel(1);
        t.setCorrectCount(0); // precisa de 5 → 1 acerto não sobe
        when(trilhaLevelRepository.findByUserIdAndTrilhaKey(userId, "Matemática")).thenReturn(Optional.of(t));

        var out = service.onCorrectAnswer(user, progress, "Matemática", false);

        assertThat(out.grant()).isNull();
        assertThat(out.progress().leveledUp()).isFalse();
        assertThat(out.progress().correctInLevel()).isEqualTo(1);
        assertThat(out.progress().correctNeeded()).isEqualTo(5);
        verify(powerUpRepository, never()).findByActiveTrueOrderByPositionAsc();
    }

    @Test
    void subirNivelConcedePowerUpSorteadoEAdicionaAoInventario() {
        UserTrilhaLevel t = new UserTrilhaLevel(userId, "Matemática");
        t.setLevel(1);
        t.setCorrectCount(4); // +1 = 5 → sobe para o nível 2
        when(trilhaLevelRepository.findByUserIdAndTrilhaKey(userId, "Matemática")).thenReturn(Optional.of(t));
        when(powerUpRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(powerUp("skip_question", false)));
        when(userPowerUpRepository.findByUserIdAndPowerUpCode(userId, "skip_question")).thenReturn(Optional.empty());

        var out = service.onCorrectAnswer(user, progress, "Matemática", false);

        assertThat(out.progress().leveledUp()).isTrue();
        assertThat(out.progress().level()).isEqualTo(2);
        assertThat(out.grant()).isNotNull();
        assertThat(out.grant().code()).isEqualTo("skip_question");
        assertThat(out.grant().quantity()).isEqualTo(1);          // Free = base
        assertThat(out.grant().canDoubleViaAd()).isTrue();
        assertThat(out.grant().premiumAutoDoubled()).isFalse();
        // Inventário recebeu +1 e o grant foi registrado (ledger).
        verify(userPowerUpRepository).save(argThat(inv -> inv.getQuantity() == 1));
        verify(grantRepository).save(any(PowerUpGrant.class));
    }

    @Test
    void premiumRecebeDobradoAutomaticamente() {
        UserTrilhaLevel t = new UserTrilhaLevel(userId, "Matemática");
        t.setLevel(1);
        t.setCorrectCount(4);
        when(trilhaLevelRepository.findByUserIdAndTrilhaKey(userId, "Matemática")).thenReturn(Optional.of(t));
        when(powerUpRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(powerUp("skip_question", false)));
        when(userPowerUpRepository.findByUserIdAndPowerUpCode(userId, "skip_question")).thenReturn(Optional.empty());

        var out = service.onCorrectAnswer(user, progress, "Matemática", true);

        assertThat(out.grant().quantity()).isEqualTo(2);          // Premium = dobrado
        assertThat(out.grant().premiumAutoDoubled()).isTrue();
        assertThat(out.grant().canDoubleViaAd()).isFalse();
    }

    @Test
    void premiumNaoSorteiaPowerUpFreeOnly() {
        UserTrilhaLevel t = new UserTrilhaLevel(userId, "Matemática");
        t.setLevel(1);
        t.setCorrectCount(4);
        when(trilhaLevelRepository.findByUserIdAndTrilhaKey(userId, "Matemática")).thenReturn(Optional.of(t));
        // Só há um power-up e ele é free_only → pool vazio para Premium.
        when(powerUpRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(powerUp("extra_heart", true)));

        var out = service.onCorrectAnswer(user, progress, "Matemática", true);

        assertThat(out.progress().leveledUp()).isTrue();
        assertThat(out.grant()).isNull();                        // nada elegível para sortear
    }

    @Test
    void dobrarConcessaoCreditaUmaVezSo() {
        UUID grantId = UUID.randomUUID();
        PowerUpGrant g = new PowerUpGrant();
        g.setId(grantId);
        g.setUserId(userId);
        g.setPowerUpCode("skip_question");
        g.setBaseQuantity(1);
        g.setDoubled(false);
        when(grantRepository.findById(grantId)).thenReturn(Optional.of(g));
        when(powerUpRepository.findById("skip_question")).thenReturn(Optional.of(powerUp("skip_question", false)));
        when(userPowerUpRepository.findByUserIdAndPowerUpCode(userId, "skip_question")).thenReturn(Optional.empty());

        PowerUpGrantDto first = service.doubleGrant(userId, grantId);
        assertThat(first.quantity()).isEqualTo(2);
        assertThat(g.isDoubled()).isTrue();

        // Segunda chamada é idempotente (não credita de novo).
        service.doubleGrant(userId, grantId);
        verify(userPowerUpRepository, times(1)).save(any(UserPowerUp.class));
    }

    @Test
    void consumirSemInventarioLancaErro() {
        when(userPowerUpRepository.findByUserIdAndPowerUpCode(userId, "skip_question")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.consume(userId, "skip_question"))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void consumirDecrementaQuantidade() {
        UserPowerUp inv = new UserPowerUp(userId, "skip_question", 2);
        when(userPowerUpRepository.findByUserIdAndPowerUpCode(userId, "skip_question")).thenReturn(Optional.of(inv));
        int remaining = service.consume(userId, "skip_question");
        assertThat(remaining).isEqualTo(1);
        verify(userPowerUpRepository).save(argThat(i -> i.getQuantity() == 1));
    }
}
