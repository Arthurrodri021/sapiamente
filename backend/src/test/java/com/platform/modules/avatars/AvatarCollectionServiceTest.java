package com.platform.modules.avatars;

import com.platform.modules.avatars.dto.AvatarCollectionResponse;
import com.platform.modules.avatars.dto.AvatarCollectionResponse.AvatarItem;
import com.platform.modules.avatars.dto.AvatarPrize;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AvatarCollectionServiceTest {

    @Mock UserAvatarUnlockRepository unlockRepository;
    @Mock UserRepository userRepository;
    @Mock SettingsService settingsService;

    private AvatarCollectionService service;
    private final UUID userId = UUID.randomUUID();

    private static final LocalDate DECEMBER = LocalDate.of(2026, 12, 2);
    private static final LocalDate MAY = LocalDate.of(2026, 5, 6); // sem época

    @BeforeEach
    void setUp() {
        service = new AvatarCollectionService(unlockRepository, userRepository, settingsService);
    }

    private UserAvatarUnlock unlock(String id) {
        return UserAvatarUnlock.builder().userId(userId).avatarId(id).source("DAILY_REWARD").build();
    }

    private List<String> idsOf(AvatarCatalog.Category c) {
        return AvatarCatalog.ALL.stream().filter(d -> d.category() == c).map(AvatarCatalog.AvatarDef::id).toList();
    }

    @Test
    void catalog_hasFourStartersAndUniqueIds() {
        assertThat(idsOf(AvatarCatalog.Category.STARTER)).containsExactly("sapo", "coruja", "gato", "cachorro");
        assertThat(AvatarCatalog.ALL).extracting(AvatarCatalog.AvatarDef::id).doesNotHaveDuplicates();
        assertThat(AvatarCatalog.ALL).filteredOn(d -> d.category() == AvatarCatalog.Category.SEASONAL)
            .allMatch(d -> d.season() != null);
    }

    @Test
    void collection_newUser_onlyStartersUnlocked() {
        when(unlockRepository.findByUserId(userId)).thenReturn(List.of());

        AvatarCollectionResponse r = service.getCollection(userId, MAY);

        assertThat(r.unlockedCount()).isEqualTo(4);
        assertThat(r.totalCount()).isEqualTo(AvatarCatalog.ALL.size());
        assertThat(r.currentSeason()).isNull();
        AvatarItem panda = r.items().stream().filter(i -> i.id().equals("panda")).findFirst().orElseThrow();
        assertThat(panda.unlocked()).isFalse();
        assertThat(panda.howToUnlock()).contains("quarta-feira");
        AvatarItem rena = r.items().stream().filter(i -> i.id().equals("rena-natal")).findFirst().orElseThrow();
        assertThat(rena.howToUnlock()).isEqualTo("Natal · volta em dezembro");
    }

    @Test
    void collection_ownedAvatarIsUnlocked_andSeasonIsReported() {
        when(unlockRepository.findByUserId(userId)).thenReturn(List.of(unlock("rena-natal")));

        AvatarCollectionResponse r = service.getCollection(userId, DECEMBER);

        assertThat(r.unlockedCount()).isEqualTo(5);
        assertThat(r.currentSeason()).isEqualTo("NATAL");
        AvatarItem rena = r.items().stream().filter(i -> i.id().equals("rena-natal")).findFirst().orElseThrow();
        assertThat(rena.unlocked()).isTrue();
        assertThat(rena.inSeason()).isTrue();
        assertThat(rena.howToUnlock()).isNull();
    }

    @Test
    void grantForReward_inSeason_prefersSeasonalNotOwned() {
        when(unlockRepository.findByUserId(userId)).thenReturn(List.of(unlock("urso-natal")));

        Optional<AvatarPrize> prize = service.grantForReward(userId, DECEMBER);

        assertThat(prize).map(AvatarPrize::id).contains("rena-natal");
        assertThat(prize).map(AvatarPrize::seasonLabel).contains("Natal");
        ArgumentCaptor<UserAvatarUnlock> saved = ArgumentCaptor.forClass(UserAvatarUnlock.class);
        verify(unlockRepository).save(saved.capture());
        assertThat(saved.getValue().getAvatarId()).isEqualTo("rena-natal");
    }

    @Test
    void grantForReward_seasonCompleteOrNoSeason_givesAnimalNotOwned() {
        when(unlockRepository.findByUserId(userId)).thenReturn(List.of(unlock("urso-natal"), unlock("rena-natal")));

        Optional<AvatarPrize> prize = service.grantForReward(userId, DECEMBER);

        assertThat(prize).isPresent();
        assertThat(idsOf(AvatarCatalog.Category.ANIMAL)).contains(prize.get().id());
        assertThat(prize.get().seasonLabel()).isNull();
    }

    @Test
    void grantForReward_ownsEverything_returnsEmpty() {
        List<UserAvatarUnlock> all = AvatarCatalog.ALL.stream().filter(d -> !d.isStarter())
            .map(d -> unlock(d.id())).toList();
        when(unlockRepository.findByUserId(userId)).thenReturn(all);

        assertThat(service.grantForReward(userId, MAY)).isEmpty();
        verify(unlockRepository, never()).save(any());
    }

    @Test
    void rewardPreview_reportsSeasonLabelOrBlank() {
        when(unlockRepository.findByUserId(userId)).thenReturn(List.of());

        assertThat(service.rewardPreview(userId, DECEMBER)).contains("Natal");
        assertThat(service.rewardPreview(userId, MAY)).contains("");
    }

    @Test
    void isUsable_starterOrOwned_unknownIsFalse() {
        when(unlockRepository.existsByUserIdAndAvatarId(userId, "panda")).thenReturn(true);
        when(unlockRepository.existsByUserIdAndAvatarId(userId, "lobo")).thenReturn(false);

        assertThat(service.isUsable(userId, "sapo")).isTrue();
        assertThat(service.isUsable(userId, "panda")).isTrue();
        assertThat(service.isUsable(userId, "lobo")).isFalse();
        assertThat(service.isUsable(userId, "nao-existe")).isFalse();
    }
}
