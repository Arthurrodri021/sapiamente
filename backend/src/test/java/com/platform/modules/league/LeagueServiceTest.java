package com.platform.modules.league;

import com.platform.modules.league.dto.LeagueResponse;
import com.platform.modules.league.entity.LeagueMembership;
import com.platform.modules.league.entity.LeaguePlacement;
import com.platform.modules.profile.UserAvatarRepository;
import com.platform.modules.ranking.RankingEntryRepository;
import com.platform.modules.ranking.entity.RankingEntry;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.ZoneId;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LeagueServiceTest {

    @Mock LeagueMembershipRepository membershipRepository;
    @Mock LeaguePlacementRepository placementRepository;
    @Mock RankingEntryRepository rankingEntryRepository;
    @Mock UserRepository userRepository;
    @Mock UserAvatarRepository userAvatarRepository;
    @Mock SettingsService settingsService;
    @InjectMocks LeagueService service;

    private final ZoneId zone = ZoneId.of("America/Sao_Paulo");

    private User user(UUID id, String name) {
        return User.builder().id(id).name(name).email(name + "@x.com").passwordHash("h").build();
    }

    private RankingEntry entry(UUID uid, long score) {
        RankingEntry e = RankingEntry.builder().board("LEAGUE_XP").cycle("c").userId(uid).build();
        e.setScore(score);
        return e;
    }

    private LeaguePlacement placement(UUID uid, int tier, int cohort) {
        return LeaguePlacement.builder().userId(uid).cycle("c").tier(tier).cohort(cohort).build();
    }

    @Test
    void getMyLeague_novoUsuario_alocaSalaEOrdenaPorXp() {
        when(settingsService.getZone()).thenReturn(zone);
        when(settingsService.getInt(eq("gamification.league.promote_count"), anyInt())).thenReturn(7);
        when(settingsService.getInt(eq("gamification.league.cohort_size"), anyInt())).thenReturn(30);

        UUID me = UUID.randomUUID(), o1 = UUID.randomUUID(), o2 = UUID.randomUUID();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user(me, "ana")));

        // Sem matrícula (cria Bronze) e sem sala (aloca na coorte 0).
        when(membershipRepository.findById(me)).thenReturn(Optional.empty());
        when(membershipRepository.save(any(LeagueMembership.class))).thenAnswer(i -> i.getArgument(0));
        when(placementRepository.findByUserIdAndCycle(eq(me), anyString())).thenReturn(Optional.empty());
        when(placementRepository.findMaxCohort(anyString(), eq(0))).thenReturn(null);
        when(placementRepository.save(any(LeaguePlacement.class))).thenAnswer(i -> i.getArgument(0));

        // A sala (Bronze, coorte 0) tem os 3 — e são os únicos jogadores da semana.
        when(placementRepository.findByCycle(anyString()))
            .thenReturn(new ArrayList<>(List.of(placement(me, 0, 0), placement(o1, 0, 0), placement(o2, 0, 0))));

        when(rankingEntryRepository.findByBoardAndCycleAndUserIdIn(eq("LEAGUE_XP"), anyString(), anyCollection()))
            .thenReturn(List.of(entry(me, 50), entry(o1, 100), entry(o2, 10)));
        when(userRepository.findAllById(anyCollection()))
            .thenReturn(List.of(user(me, "ana"), user(o1, "bia"), user(o2, "caio")));
        when(userAvatarRepository.findExistingIds(anyCollection())).thenReturn(Set.of());

        LeagueResponse res = service.getMyLeague("ana@x.com");

        assertThat(res.tier()).isEqualTo("BRONZE");
        assertThat(res.relegateCount()).isZero();                 // Bronze não rebaixa
        assertThat(res.promoteCount()).isEqualTo(3);              // guarda: min(7, sala de 3)
        assertThat(res.entries()).hasSize(3);
        assertThat(res.entries().get(0).userId()).isEqualTo(o1.toString());  // 100 XP na frente
        assertThat(res.myRank()).isEqualTo(2);
        assertThat(res.myXp()).isEqualTo(50);
        verify(membershipRepository).save(any(LeagueMembership.class));       // criou matrícula
        verify(placementRepository).save(any(LeaguePlacement.class));         // criou a alocação na sala
    }

    @Test
    void getMyLeague_mostraTodasAsDivisoes_comRankEZonaPorSala() {
        when(settingsService.getZone()).thenReturn(zone);
        when(settingsService.getInt(eq("gamification.league.promote_count"), anyInt())).thenReturn(1);
        when(settingsService.getInt(eq("gamification.league.relegate_count"), anyInt())).thenReturn(1);

        // Eu: sozinho na Safira (3). Outros 3 no Diamante (5), mesma sala.
        UUID me = UUID.randomUUID(), d1 = UUID.randomUUID(), d2 = UUID.randomUUID(), d3 = UUID.randomUUID();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user(me, "ana")));
        when(membershipRepository.findById(me))
            .thenReturn(Optional.of(LeagueMembership.builder().userId(me).tier(3).build()));
        when(placementRepository.findByUserIdAndCycle(eq(me), anyString()))
            .thenReturn(Optional.of(placement(me, 3, 0)));
        when(placementRepository.findByCycle(anyString())).thenReturn(new ArrayList<>(List.of(
            placement(me, 3, 0), placement(d1, 5, 0), placement(d2, 5, 0), placement(d3, 5, 0))));
        when(rankingEntryRepository.findByBoardAndCycleAndUserIdIn(eq("LEAGUE_XP"), anyString(), anyCollection()))
            .thenReturn(List.of(entry(me, 900), entry(d1, 10), entry(d2, 300), entry(d3, 50)));
        when(userRepository.findAllById(anyCollection()))
            .thenReturn(List.of(user(me, "ana"), user(d1, "d1"), user(d2, "d2"), user(d3, "d3")));
        when(userAvatarRepository.findExistingIds(anyCollection())).thenReturn(Set.of());

        LeagueResponse res = service.getMyLeague("ana@x.com");

        // Todos aparecem: Diamante primeiro (por XP), depois a Safira — mesmo com mais XP.
        assertThat(res.entries()).extracting(LeagueResponse.Entry::userId)
            .containsExactly(d2.toString(), d3.toString(), d1.toString(), me.toString());
        assertThat(res.entries()).extracting(LeagueResponse.Entry::tierName)
            .containsExactly("Diamante", "Diamante", "Diamante", "Safira");
        // Rank e zona contam dentro da divisão/sala de cada um.
        assertThat(res.entries()).extracting(LeagueResponse.Entry::rank).containsExactly(1, 2, 3, 1);
        assertThat(res.entries().get(0).zone()).isEqualTo("SAFE");        // Diamante não promove
        assertThat(res.entries().get(2).zone()).isEqualTo("RELEGATION");  // último da sala do Diamante
        assertThat(res.entries().get(3).zone()).isEqualTo("PROMOTION");   // sozinho na Safira: sobe
        assertThat(res.myRank()).isEqualTo(1);
        assertThat(res.tierName()).isEqualTo("Safira");
    }

    @Test
    void ensurePlaced_empacotaNaProximaSalaQuandoAtualCheia() {
        when(settingsService.getZone()).thenReturn(zone);
        when(settingsService.getInt(eq("gamification.league.cohort_size"), anyInt())).thenReturn(2); // sala de 2

        UUID uid = UUID.randomUUID();
        when(placementRepository.existsByUserIdAndCycle(eq(uid), anyString())).thenReturn(false);
        when(membershipRepository.findById(uid))
            .thenReturn(Optional.of(LeagueMembership.builder().userId(uid).tier(0).build()));
        when(placementRepository.findMaxCohort(anyString(), eq(0))).thenReturn(0);          // já existe a sala 0
        when(placementRepository.countByCycleAndTierAndCohort(anyString(), eq(0), eq(0))).thenReturn(2L); // cheia
        when(placementRepository.save(any(LeaguePlacement.class))).thenAnswer(i -> i.getArgument(0));

        service.ensurePlaced(uid);

        ArgumentCaptor<LeaguePlacement> cap = ArgumentCaptor.forClass(LeaguePlacement.class);
        verify(placementRepository).save(cap.capture());
        assertThat(cap.getValue().getCohort()).isEqualTo(1);     // abriu a próxima sala
        assertThat(cap.getValue().getTier()).isEqualTo(0);
    }

    @Test
    void ensurePlaced_naoRealocaSeJaTemSalaNaSemana() {
        when(settingsService.getZone()).thenReturn(zone);
        UUID uid = UUID.randomUUID();
        when(placementRepository.existsByUserIdAndCycle(eq(uid), anyString())).thenReturn(true);

        service.ensurePlaced(uid);

        verify(placementRepository, never()).save(any());
        verify(placementRepository, never()).findMaxCohort(anyString(), anyInt());
    }

    @Test
    void closeWeek_promoveERebaixaPorSala() {
        when(settingsService.getZone()).thenReturn(zone);
        when(settingsService.getInt(eq("gamification.league.promote_count"), anyInt())).thenReturn(7);
        when(settingsService.getInt(eq("gamification.league.relegate_count"), anyInt())).thenReturn(5);
        when(membershipRepository.existsByLastResultCycle(anyString())).thenReturn(false);

        // 15 membros de OURO (tier 2), MESMA sala (coorte 0), XP 15..1 (u1 no topo).
        Map<UUID, LeagueMembership> byId = new LinkedHashMap<>();
        List<LeaguePlacement> placements = new ArrayList<>();
        List<RankingEntry> week = new ArrayList<>();
        List<UUID> ordered = new ArrayList<>();
        for (int i = 1; i <= 15; i++) {
            UUID uid = UUID.randomUUID();
            ordered.add(uid);
            byId.put(uid, LeagueMembership.builder().userId(uid).tier(2).build());
            placements.add(placement(uid, 2, 0));
            week.add(entry(uid, 16 - i)); // u1=15 ... u15=1
        }
        when(placementRepository.findByCycle(anyString())).thenReturn(placements);
        when(rankingEntryRepository.findByBoardAndCycle(eq("LEAGUE_XP"), anyString())).thenReturn(week);
        when(membershipRepository.findAllById(anyCollection())).thenReturn(new ArrayList<>(byId.values()));
        when(membershipRepository.saveAll(anyList())).thenAnswer(i -> i.getArgument(0));

        int moved = service.closeWeek();

        assertThat(moved).isEqualTo(12); // 7 sobem + 5 descem
        assertThat(byId.get(ordered.get(0)).getTier()).isEqualTo(3);   // u1 (topo) → Safira
        assertThat(byId.get(ordered.get(0)).getLastResult()).isEqualTo("PROMOTED");
        assertThat(byId.get(ordered.get(14)).getTier()).isEqualTo(1);  // u15 (fundo) → Prata
        assertThat(byId.get(ordered.get(14)).getLastResult()).isEqualTo("RELEGATED");
        assertThat(byId.get(ordered.get(8)).getTier()).isEqualTo(2);   // u9 (meio) → permanece
        assertThat(byId.get(ordered.get(8)).getLastResult()).isEqualTo("STAYED");
    }

    @Test
    void closeWeek_idempotente_naoReprocessaMesmaSemana() {
        when(settingsService.getZone()).thenReturn(zone);
        when(membershipRepository.existsByLastResultCycle(anyString())).thenReturn(true);

        int moved = service.closeWeek();

        assertThat(moved).isZero();
        verify(placementRepository, never()).findByCycle(anyString());
        verify(membershipRepository, never()).saveAll(anyList());
    }

    @Test
    void closeWeek_semAlocacoes_naoFazNada() {
        when(settingsService.getZone()).thenReturn(zone);
        when(membershipRepository.existsByLastResultCycle(anyString())).thenReturn(false);
        when(placementRepository.findByCycle(anyString())).thenReturn(List.of());

        int moved = service.closeWeek();

        assertThat(moved).isZero();
        verify(membershipRepository, never()).saveAll(anyList());
    }
}
