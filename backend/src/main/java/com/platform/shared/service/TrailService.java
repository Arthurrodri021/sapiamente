package com.platform.shared.service;

import com.platform.shared.entity.TrailNode;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserTrailProgress;
import com.platform.shared.repository.TrailNodeRepository;
import com.platform.shared.repository.UserTrailProgressRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Avança a trilha de progresso do usuário ao concluir uma atividade de estudo
 * (simulado, sessão de roleta etc.).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TrailService {

    private final TrailNodeRepository trailNodeRepository;
    private final UserTrailProgressRepository userTrailProgressRepository;

    /**
     * Avança a trilha do usuário.
     * Primeira atividade: marca o nó 1 como DONE e o nó 2 como CURRENT.
     * Demais: o nó CURRENT vira DONE e o próximo (position+1) vira CURRENT.
     *
     * @return true quando algo avançou; false quando não há nós ativos ou a trilha já está completa.
     */
    @Transactional
    public boolean advance(User user) {
        List<TrailNode> nodes = trailNodeRepository.findByActiveTrueOrderByPositionAsc();
        if (nodes.isEmpty()) return false;

        List<UserTrailProgress> progress = userTrailProgressRepository.findByIdUserId(user.getId());

        if (progress.isEmpty()) {
            // Primeira atividade: marca nó 1 como DONE e nó 2 como CURRENT
            save(user.getId(), nodes.get(0).getId(), "DONE");
            if (nodes.size() > 1) save(user.getId(), nodes.get(1).getId(), "CURRENT");
            log.info("event=trail_advanced user_id={}", user.getId());
            return true;
        }

        // Posição concluída até agora: o nó CURRENT (se houver) vira DONE; se não
        // houver CURRENT (ex.: trilha antiga de 5 nós concluída antes da expansão
        // para 10), retoma do maior DONE — auto-cura do estado travado.
        int completedThrough;
        var current = progress.stream().filter(p -> "CURRENT".equals(p.getState())).findFirst();
        if (current.isPresent()) {
            UserTrailProgress c = current.get();
            c.setState("DONE");
            c.setCompletedAt(Instant.now());
            userTrailProgressRepository.save(c);
            completedThrough = positionOf(nodes, c.getId().getTrailNodeId());
        } else {
            completedThrough = progress.stream()
                .filter(p -> "DONE".equals(p.getState()))
                .mapToInt(p -> positionOf(nodes, p.getId().getTrailNodeId()))
                .max().orElse(0);
        }

        var next = nodes.stream()
            .filter(n -> n.getPosition() == completedThrough + 1)
            .findFirst();
        if (next.isPresent()) {
            save(user.getId(), next.get().getId(), "CURRENT");
            log.info("event=trail_advanced user_id={}", user.getId());
            return true;
        }

        log.info("event=trail_completed user_id={}", user.getId());
        // Sem próximo nó: avançou se ao menos marcou o último CURRENT como DONE.
        return current.isPresent();
    }

    /**
     * Posição alcançada na trilha de progresso (o maior nó CURRENT ou DONE do usuário).
     * É o que desbloqueia as trilhas da roleta: a trilha na posição i fica liberada quando
     * a trilha de progresso chegou ao nó i. Sem nenhum progresso ainda → posição 1 (nó inicial).
     */
    @Transactional(readOnly = true)
    public int reachedPosition(UUID userId) {
        List<UserTrailProgress> progress = userTrailProgressRepository.findByIdUserId(userId);
        if (progress.isEmpty()) return 1;

        List<TrailNode> nodes = trailNodeRepository.findByActiveTrueOrderByPositionAsc();
        Map<Integer, Integer> positionById = nodes.stream()
            .collect(Collectors.toMap(TrailNode::getId, TrailNode::getPosition));

        return progress.stream()
            .filter(p -> "CURRENT".equals(p.getState()) || "DONE".equals(p.getState()))
            .map(p -> positionById.getOrDefault(p.getId().getTrailNodeId(), 0))
            .max(Integer::compareTo)
            .orElse(1);
    }

    private int positionOf(List<TrailNode> nodes, Integer nodeId) {
        return nodes.stream()
            .filter(n -> n.getId().equals(nodeId))
            .findFirst()
            .map(TrailNode::getPosition)
            .orElse(Integer.MAX_VALUE);
    }

    private void save(UUID userId, Integer nodeId, String state) {
        UserTrailProgress p = new UserTrailProgress();
        UserTrailProgress.Id id = new UserTrailProgress.Id();
        id.setUserId(userId);
        id.setTrailNodeId(nodeId);
        p.setId(id);
        p.setState(state);
        if ("CURRENT".equals(state)) p.setStartedAt(Instant.now());
        if ("DONE".equals(state)) p.setCompletedAt(Instant.now());
        userTrailProgressRepository.save(p);
    }
}
