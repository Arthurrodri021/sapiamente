package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminChallengeDtos.*;
import com.platform.modules.challenges.ChallengeRepository;
import com.platform.modules.challenges.entity.Challenge;
import com.platform.shared.exception.BusinessException;
import com.platform.modules.exams.repository.QuestionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Administracao de desafios (somente ADMIN): listar, criar, editar, remover e alternar ativo. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminChallengeService {

    private final ChallengeRepository challengeRepository;
    private final QuestionRepository questionRepository;

    /** Disciplinas (subjects) disponíveis para o filtro de conteúdo do desafio. */
    @Transactional(readOnly = true)
    public List<String> availableSubjects() {
        return questionRepository.findDistinctSubjects().stream()
            .filter(s -> s != null && !s.isBlank())
            .sorted(String.CASE_INSENSITIVE_ORDER)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<ChallengeResponse> list(Boolean active) {
        List<Challenge> items = active == null
            ? challengeRepository.findAllByOrderByCreatedAtDesc()
            : challengeRepository.findByActiveOrderByCreatedAtDesc(active);
        return items.stream().map(this::toResponse).toList();
    }

    @Transactional
    public ChallengeResponse create(CreateChallengeRequest req) {
        String code = normalizeCode(req.code());
        if (challengeRepository.existsByCode(code)) {
            throw BusinessException.conflict("Já existe um desafio com o código " + code);
        }
        String scope = validateScope(req.scope());
        String goalType = validateGoalType(req.goalType());
        validateWindow(req.startsAt(), req.endsAt());

        Challenge challenge = challengeRepository.save(Challenge.builder()
            .code(code)
            .title(req.title().trim())
            .description(blankToNull(req.description()))
            .scope(scope)
            .goalType(goalType)
            .goalTarget(req.goalTarget())
            .contentFilter(resolveContentFilter(goalType, req.contentFilter()))
            .rewardXp(req.rewardXp())
            .rewardCoins(req.rewardCoins())
            .startsAt(req.startsAt())
            .endsAt(req.endsAt())
            .active(req.active() == null || req.active())
            .build());
        log.info("event=admin_challenge_created id={} code={} scope={} goalType={}",
            challenge.getId(), code, scope, goalType);
        return toResponse(challenge);
    }

    @Transactional
    public ChallengeResponse update(UUID id, UpdateChallengeRequest req) {
        Challenge challenge = challengeRepository.findById(id)
            .orElseThrow(() -> BusinessException.notFound("Desafio"));
        String code = normalizeCode(req.code());
        if (challengeRepository.existsByCodeAndIdNot(code, id)) {
            throw BusinessException.conflict("Já existe um desafio com o código " + code);
        }
        String scope = validateScope(req.scope());
        String goalType = validateGoalType(req.goalType());
        validateWindow(req.startsAt(), req.endsAt());

        challenge.setCode(code);
        challenge.setTitle(req.title().trim());
        challenge.setDescription(blankToNull(req.description()));
        challenge.setScope(scope);
        challenge.setGoalType(goalType);
        challenge.setGoalTarget(req.goalTarget());
        challenge.setContentFilter(resolveContentFilter(goalType, req.contentFilter()));
        challenge.setRewardXp(req.rewardXp());
        challenge.setRewardCoins(req.rewardCoins());
        challenge.setStartsAt(req.startsAt());
        challenge.setEndsAt(req.endsAt());
        challenge.setActive(req.active() == null || req.active());
        challenge.setUpdatedAt(Instant.now());
        challengeRepository.save(challenge);
        log.info("event=admin_challenge_updated id={} code={}", id, code);
        return toResponse(challenge);
    }

    @Transactional
    public void delete(UUID id) {
        Challenge challenge = challengeRepository.findById(id)
            .orElseThrow(() -> BusinessException.notFound("Desafio"));
        challengeRepository.delete(challenge);
        log.info("event=admin_challenge_deleted id={} code={}", id, challenge.getCode());
    }

    @Transactional
    public ChallengeResponse setActive(UUID id, boolean active) {
        Challenge challenge = challengeRepository.findById(id)
            .orElseThrow(() -> BusinessException.notFound("Desafio"));
        challenge.setActive(active);
        challenge.setUpdatedAt(Instant.now());
        challengeRepository.save(challenge);
        log.info("event=admin_challenge_active_changed id={} active={}", id, active);
        return toResponse(challenge);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private String normalizeCode(String code) {
        return code.trim().toUpperCase();
    }

    private String validateScope(String scope) {
        String value = scope == null ? "" : scope.trim().toUpperCase();
        if (!Challenge.SCOPES.contains(value)) {
            throw BusinessException.badRequest("Escopo inválido. Use DAILY ou WEEKLY.");
        }
        return value;
    }

    private String validateGoalType(String goalType) {
        String value = goalType == null ? "" : goalType.trim().toUpperCase();
        if (!Challenge.GOAL_TYPES.contains(value)) {
            throw BusinessException.badRequest("Tipo de meta inválido.");
        }
        return value;
    }

    private void validateWindow(LocalDate startsAt, LocalDate endsAt) {
        if (startsAt != null && endsAt != null && endsAt.isBefore(startsAt)) {
            throw BusinessException.badRequest("A data de término deve ser igual ou posterior à de início.");
        }
    }

    private String blankToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    /**
     * Só metas baseadas em questão (ANSWER_QUESTIONS / CORRECT_STREAK) aceitam filtro de conteúdo;
     * para as demais o filtro é ignorado (armazenado como null para não confundir o motor/UI).
     */
    private String resolveContentFilter(String goalType, String contentFilter) {
        if (!Challenge.CONTENT_AWARE_GOALS.contains(goalType)) return null;
        return blankToNull(contentFilter);
    }

    private ChallengeResponse toResponse(Challenge c) {
        return new ChallengeResponse(
            c.getId().toString(),
            c.getCode(),
            c.getTitle(),
            c.getDescription(),
            c.getScope(),
            c.getGoalType(),
            c.getGoalTarget(),
            c.getContentFilter(),
            c.getRewardXp(),
            c.getRewardCoins(),
            c.getStartsAt(),
            c.getEndsAt(),
            c.isActive(),
            c.getCreatedAt() == null ? null : c.getCreatedAt().toString(),
            c.getUpdatedAt() == null ? null : c.getUpdatedAt().toString());
    }
}
