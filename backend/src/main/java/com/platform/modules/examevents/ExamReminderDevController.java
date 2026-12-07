package com.platform.modules.examevents;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * SÓ NO PERFIL {@code dev}: roda agora o lembrete "prova chegando" (normalmente às 9h), para testar
 * localmente. Respeita preferências e o dedup do {@code notification_log}. Não existe em prod.
 */
@Profile("dev")
@RestController
@RequestMapping("/api/exam-events/dev")
@RequiredArgsConstructor
public class ExamReminderDevController {

    private final ExamReminderService examReminderService;

    @PostMapping("/remind")
    public ResponseEntity<Map<String, Object>> remind() {
        return ResponseEntity.ok(Map.of("sent", examReminderService.sendExamReminders()));
    }
}
