package com.platform.modules.league;

import com.platform.modules.league.dto.LeagueResponse;
import com.platform.modules.league.entity.LeagueMembership;
import com.platform.modules.league.entity.LeaguePlacement;
import com.platform.modules.profile.UserAvatarRepository;
import com.platform.modules.ranking.RankingBoards;
import com.platform.modules.ranking.RankingEntryRepository;
import com.platform.modules.ranking.RankingPeriod;
import com.platform.modules.ranking.entity.RankingEntry;
import com.platform.shared.entity.User;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Ligas semanais (estilo Duolingo) com SALAS (coortes) de ~30. Divisões (Bronze..Diamante) com
 * promoção/rebaixamento por sala. O XP semanal vem do board {@code LEAGUE_XP} (alimentado centralmente
 * pelo {@code XpService.credit}); a divisão persistente de cada usuário fica em {@code league_memberships}
 * e a sala da semana em {@code league_placements}. O {@link LeagueResetJob} vira a semana.
 *
 * <p><b>Salas:</b> dentro de um tier, os usuários ativos da semana são empacotados em salas de
 * {@code gamification.league.cohort_size} na ordem em que ganham o primeiro XP (ver {@link #ensurePlaced}).
 * O placar e a promoção/rebaixamento acontecem DENTRO da sala — não no tier inteiro — para preservar a
 * disputa "sala de 30" mesmo com a base crescendo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LeagueService {

    static final String RESULT_PROMOTED  = "PROMOTED";
    static final String RESULT_RELEGATED = "RELEGATED";
    static final String RESULT_STAYED    = "STAYED";
    static final String ZONE_PROMOTION   = "PROMOTION";
    static final String ZONE_RELEGATION  = "RELEGATION";
    static final String ZONE_SAFE        = "SAFE";

    private static final int DEFAULT_PROMOTE     = 7;
    private static final int DEFAULT_RELEGATE    = 5;
    private static final int DEFAULT_COHORT_SIZE = 30;
    /** Teto de linhas no placar geral da liga (o usuário sempre entra, mesmo fora do teto). */
    private static final int MAX_ENTRIES = 200;

    private final LeagueMembershipRepository membershipRepository;
    private final LeaguePlacementRepository placementRepository;
    private final RankingEntryRepository rankingEntryRepository;
    private final UserRepository userRepository;
    private final UserAvatarRepository userAvatarRepository;
    private final SettingsService settingsService;

    /**
     * Garante que o usuário tem uma sala nesta semana (chamado no funil de XP — 1º XP da semana aloca).
     * Barato após a 1ª chamada da semana (um SELECT por checagem). Roda na transação do caller.
     */
    @Transactional
    public void ensurePlaced(UUID uid) {
        String cycle = currentCycle();
        if (placementRepository.existsByUserIdAndCycle(uid, cycle)) return;
        LeagueMembership membership = ensureMembership(uid);
        assignCohort(uid, membership.getTier(), cycle);
    }

    /** Liga do usuário na semana atual (cria a matrícula em Bronze e a sala na primeira vez). */
    @Transactional
    public LeagueResponse getMyLeague(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado."));
        UUID uid = user.getId();
        LeagueMembership membership = ensureMembership(uid);
        String cycle = currentCycle();

        // Sala do usuário nesta semana (aloca agora se ainda não pontuou nem abriu a liga).
        LeaguePlacement myPlacement = placementRepository.findByUserIdAndCycle(uid, cycle)
            .orElseGet(() -> assignCohort(uid, membership.getTier(), cycle));
        LeagueTier tier = LeagueTier.fromIndex(myPlacement.getTier());

        // Placar exibido: TODOS os jogadores da semana (todas as divisões e salas), cada um com a
        // sua divisão. A disputa (sobe/desce) continua acontecendo DENTRO de cada sala.
        List<LeaguePlacement> all = new ArrayList<>(placementRepository.findByCycle(cycle));
        if (all.stream().noneMatch(p -> p.getUserId().equals(uid))) all.add(myPlacement);
        Map<UUID, Long> xpByUser = weeklyXp(cycle, all.stream().map(LeaguePlacement::getUserId).toList());
        Map<UUID, Integer> tierByUser = all.stream()
            .collect(Collectors.toMap(LeaguePlacement::getUserId, LeaguePlacement::getTier, (a, b) -> a));

        // Zona de cada jogador, calculada na sala dele (mesma regra do fechamento semanal).
        Map<UUID, String> zoneByUser = new HashMap<>();
        int promote = 0, relegate = 0, myRank = 0;
        Map<String, List<LeaguePlacement>> rooms = all.stream()
            .collect(Collectors.groupingBy(p -> p.getTier() + ":" + p.getCohort()));
        for (List<LeaguePlacement> room : rooms.values()) {
            List<UUID> members = room.stream().map(LeaguePlacement::getUserId)
                .sorted((a, b) -> compareForRank(a, b, xpByUser)).toList();
            int[] eff = effectiveCounts(LeagueTier.fromIndex(room.get(0).getTier()), members.size());
            for (int i = 0; i < members.size(); i++) {
                zoneByUser.put(members.get(i), zoneFor(i + 1, members.size(), eff[0], eff[1]));
                if (members.get(i).equals(uid)) {
                    myRank = i + 1;
                    promote = eff[0];
                    relegate = eff[1];
                }
            }
        }

        // Ordem: divisão mais alta primeiro, depois XP. O rank é a posição DENTRO da divisão.
        List<UUID> ordered = all.stream().map(LeaguePlacement::getUserId)
            .sorted((a, b) -> {
                int byTier = Integer.compare(tierByUser.get(b), tierByUser.get(a));
                return byTier != 0 ? byTier : compareForRank(a, b, xpByUser);
            })
            .toList();
        Map<UUID, Integer> rankInTier = new HashMap<>();
        Map<Integer, Integer> counterByTier = new HashMap<>();
        for (UUID id : ordered) {
            rankInTier.put(id, counterByTier.merge(tierByUser.get(id), 1, Integer::sum));
        }
        // Teto da lista (base grande): os primeiros MAX_ENTRIES + o próprio usuário.
        List<UUID> shown = new ArrayList<>(ordered.stream().limit(MAX_ENTRIES).toList());
        if (!shown.contains(uid)) shown.add(uid);

        Map<UUID, String> names = namesOf(shown);
        Set<UUID> withAvatar = userAvatarRepository.findExistingIds(shown);

        List<LeagueResponse.Entry> entries = new ArrayList<>(shown.size());
        for (UUID id : shown) {
            LeagueTier t = LeagueTier.fromIndex(tierByUser.get(id));
            entries.add(new LeagueResponse.Entry(rankInTier.get(id), id.toString(),
                names.getOrDefault(id, "—"), withAvatar.contains(id), xpByUser.getOrDefault(id, 0L),
                id.equals(uid), zoneByUser.getOrDefault(id, ZONE_SAFE),
                t.index(), t.displayName(), t.emoji()));
        }
        long myXp = xpByUser.getOrDefault(uid, 0L);

        // Banner: só mostra o resultado do fechamento da semana IMEDIATAMENTE anterior, e só se moveu.
        String lastResult = null;
        if (membership.getLastResult() != null
            && !RESULT_STAYED.equals(membership.getLastResult())
            && previousCycle().equals(membership.getLastResultCycle())) {
            lastResult = membership.getLastResult();
        }

        return new LeagueResponse(tier.name(), tier.displayName(), tier.emoji(), tier.index(),
            LeagueTier.count(), cycle, promote, relegate, myRank, myXp, lastResult, entries);
    }

    /**
     * Fecha a semana ENCERRADA: reclassifica cada SALA (sobem os primeiros, descem os últimos) e grava o
     * resultado por usuário na matrícula (tier da próxima semana). Idempotente — não reprocessa a mesma
     * semana. Retorna quantos moveram.
     */
    @Transactional
    public int closeWeek() {
        String endedCycle = RankingPeriod.WEEKLY.cycleKey(today().minusWeeks(1));
        if (membershipRepository.existsByLastResultCycle(endedCycle)) {
            return 0; // já processado
        }

        List<LeaguePlacement> placements = placementRepository.findByCycle(endedCycle);
        if (placements.isEmpty()) return 0;

        // XP da semana encerrada por usuário.
        Map<UUID, Long> xpByUser = new HashMap<>();
        for (RankingEntry e : rankingEntryRepository.findByBoardAndCycle(RankingBoards.LEAGUE_XP, endedCycle)) {
            xpByUser.put(e.getUserId(), e.getScore());
        }

        // Matrículas de todos os alocados (defensivo: cria se faltar).
        List<UUID> allIds = placements.stream().map(LeaguePlacement::getUserId).distinct().collect(Collectors.toList());
        Map<UUID, LeagueMembership> byId = membershipRepository.findAllById(allIds).stream()
            .collect(Collectors.toMap(LeagueMembership::getUserId, m -> m));
        for (UUID uid : allIds) byId.computeIfAbsent(uid, this::ensureMembership);

        // Agrupa por sala (tier + cohort) e reclassifica cada uma.
        Map<String, List<LeaguePlacement>> rooms = placements.stream()
            .collect(Collectors.groupingBy(p -> p.getTier() + ":" + p.getCohort()));

        int moved = 0;
        List<LeagueMembership> toSave = new ArrayList<>();
        for (List<LeaguePlacement> members : rooms.values()) {
            members.sort((a, b) -> compareForRank(a.getUserId(), b.getUserId(), xpByUser));
            int total = members.size();
            LeagueTier tier = LeagueTier.fromIndex(members.get(0).getTier());
            int[] eff = effectiveCounts(tier, total);
            int promoteN = eff[0], relegateN = eff[1];

            for (int i = 0; i < total; i++) {
                LeagueMembership m = byId.get(members.get(i).getUserId());
                int rank = i + 1;
                String result;
                if (promoteN > 0 && rank <= promoteN) {
                    m.setTier(tier.promoted().index());
                    result = RESULT_PROMOTED;
                } else if (relegateN > 0 && rank > total - relegateN) {
                    m.setTier(tier.relegated().index());
                    result = RESULT_RELEGATED;
                } else {
                    result = RESULT_STAYED;
                }
                m.setLastResult(result);
                m.setLastResultCycle(endedCycle);
                if (!RESULT_STAYED.equals(result)) moved++;
                toSave.add(m);
            }
        }
        membershipRepository.saveAll(toSave);

        log.info("event=league_week_closed cycle={} rooms={} moved={}", endedCycle, rooms.size(), moved);
        return moved;
    }

    private LeagueMembership ensureMembership(UUID uid) {
        return membershipRepository.findById(uid)
            .orElseGet(() -> membershipRepository.save(
                LeagueMembership.builder().userId(uid).tier(0).build()));
    }

    /**
     * Aloca o usuário numa sala do (tier, cycle): entra na última sala que ainda tem vaga ou abre a
     * próxima. Empacotamento na ordem de chegada. Uma corrida rara pode passar a sala de 30 por 1–2 —
     * inofensivo (a PK (user_id, cycle) já impede alocação dupla do mesmo usuário).
     */
    private LeaguePlacement assignCohort(UUID uid, int tier, String cycle) {
        int size = Math.max(1, settingsService.getInt(SettingKeys.LEAGUE_COHORT_SIZE, DEFAULT_COHORT_SIZE));
        Integer maxCohort = placementRepository.findMaxCohort(cycle, tier);
        int cohort;
        if (maxCohort == null) {
            cohort = 0;
        } else {
            long count = placementRepository.countByCycleAndTierAndCohort(cycle, tier, maxCohort);
            cohort = (count < size) ? maxCohort : maxCohort + 1;
        }
        return placementRepository.save(LeaguePlacement.builder()
            .userId(uid).cycle(cycle).tier(tier).cohort(cohort).build());
    }

    private Map<UUID, Long> weeklyXp(String cycle, List<UUID> memberIds) {
        Map<UUID, Long> xp = new HashMap<>();
        if (memberIds.isEmpty()) return xp;
        for (RankingEntry e : rankingEntryRepository
            .findByBoardAndCycleAndUserIdIn(RankingBoards.LEAGUE_XP, cycle, memberIds)) {
            xp.put(e.getUserId(), e.getScore());
        }
        return xp;
    }

    /**
     * Vagas efetivas de promoção/rebaixamento para uma sala de {@code total} membros, sem sobreposição
     * (em salas pequenas a promoção tem prioridade e o rebaixamento usa só o que sobra). Bronze não
     * rebaixa; Diamante não promove.
     */
    private int[] effectiveCounts(LeagueTier tier, int total) {
        int promote = tier.isTop() ? 0 : settingsService.getInt(SettingKeys.LEAGUE_PROMOTE_COUNT, DEFAULT_PROMOTE);
        int relegate = tier.isBottom() ? 0 : settingsService.getInt(SettingKeys.LEAGUE_RELEGATE_COUNT, DEFAULT_RELEGATE);
        promote = Math.min(promote, total);
        relegate = Math.min(relegate, Math.max(0, total - promote));
        return new int[]{promote, relegate};
    }

    /** Ordenação da sala: maior XP primeiro; empate por userId (determinístico). */
    private int compareForRank(UUID a, UUID b, Map<UUID, Long> xpByUser) {
        long xa = xpByUser.getOrDefault(a, 0L);
        long xb = xpByUser.getOrDefault(b, 0L);
        if (xa != xb) return Long.compare(xb, xa);
        return a.compareTo(b);
    }

    private String zoneFor(int rank, int total, int promote, int relegate) {
        if (promote > 0 && rank <= promote) return ZONE_PROMOTION;
        if (relegate > 0 && rank > total - relegate) return ZONE_RELEGATION;
        return ZONE_SAFE;
    }

    private Map<UUID, String> namesOf(List<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        return userRepository.findAllById(ids).stream()
            .collect(Collectors.toMap(User::getId, User::getName));
    }

    private LocalDate today() { return LocalDate.now(settingsService.getZone()); }
    private String currentCycle() { return RankingPeriod.WEEKLY.cycleKey(today()); }
    private String previousCycle() { return RankingPeriod.WEEKLY.cycleKey(today().minusWeeks(1)); }
}
