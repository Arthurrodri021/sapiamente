package com.platform.modules.rewards;

import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registra em quais dias o usuário acessou a plataforma (calendário de recompensas "corrido": um dia
 * passado sem acesso aparece como perdido; com acesso e sem coleta, como "recompensa não coletada").
 * Chamado a cada requisição autenticada, mas só escreve no banco uma vez por (usuário, dia).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityDayService {

    private static final int MAX_CACHE = 50_000;

    private final UserActivityDayRepository repository;
    private final UserRepository userRepository;
    private final SettingsService settingsService;

    private final Map<String, LocalDate> lastRecorded = new ConcurrentHashMap<>();

    /** Nunca lança: falha ao registrar não pode derrubar a requisição do usuário. */
    public void record(String email) {
        if (email == null) return;
        try {
            LocalDate today = LocalDate.now(settingsService.getZone());
            if (today.equals(lastRecorded.get(email))) return;
            if (lastRecorded.size() > MAX_CACHE) lastRecorded.clear();
            userRepository.findByEmail(email).ifPresent(user -> {
                repository.insertIfAbsent(user.getId(), today);
                lastRecorded.put(email, today);
            });
        } catch (Exception e) {
            log.warn("event=activity_day_record_failed error={}", e.getMessage());
        }
    }
}
