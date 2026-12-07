package com.platform.modules.admin;

import com.platform.modules.contact.dto.ContactMessageResponse;
import com.platform.modules.contact.entity.ContactMessage;
import com.platform.modules.contact.repository.ContactMessageRepository;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Moderação das mensagens de Fale Conosco pelo admin (listar + responder por e-mail). */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminContactService {

    private final ContactMessageRepository repository;
    private final EmailProvider emailProvider;

    @Transactional(readOnly = true)
    public List<ContactMessageResponse> list(String status) {
        List<ContactMessage> rows;
        if (status == null || status.isBlank()) {
            rows = repository.findAllByOrderByCreatedAtDesc();
        } else {
            rows = repository.findByStatusOrderByCreatedAtDesc(status.trim().toUpperCase(Locale.ROOT));
        }
        return rows.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public long countPending() {
        return repository.countByStatus(ContactMessage.STATUS_PENDING);
    }

    /** Grava a resposta, marca como respondida e envia o e-mail ao remetente (best-effort). */
    @Transactional
    public ContactMessageResponse reply(UUID id, String reply, String adminEmail) {
        ContactMessage msg = repository.findById(id)
            .orElseThrow(() -> BusinessException.notFound("Mensagem"));

        msg.setReply(reply.trim());
        msg.setStatus(ContactMessage.STATUS_ANSWERED);
        msg.setRepliedBy(adminEmail);
        msg.setRepliedAt(Instant.now());
        msg.setUpdatedAt(Instant.now());
        repository.save(msg);

        emailProvider.sendContactReply(msg.getEmail(), msg.getName(), msg.getTopic(),
            msg.getMessage(), msg.getReply());

        log.info("event=contact_message_answered id={} by={}", id, adminEmail);
        return toResponse(msg);
    }

    private ContactMessageResponse toResponse(ContactMessage m) {
        return new ContactMessageResponse(
            m.getId().toString(),
            m.getName(),
            m.getEmail(),
            m.getTopic(),
            m.getMessage(),
            m.getStatus(),
            m.getUserId() != null,
            m.getReply(),
            m.getRepliedBy(),
            m.getRepliedAt() != null ? m.getRepliedAt().toString() : null,
            m.getCreatedAt() != null ? m.getCreatedAt().toString() : null
        );
    }
}
