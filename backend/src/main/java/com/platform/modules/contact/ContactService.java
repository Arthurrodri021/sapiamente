package com.platform.modules.contact;

import com.platform.modules.contact.dto.ContactRequest;
import com.platform.modules.contact.entity.ContactMessage;
import com.platform.modules.contact.repository.ContactMessageRepository;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/** Recebe mensagens públicas de Fale Conosco e expõe os temas disponíveis. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContactService {

    private final ContactMessageRepository repository;
    private final UserRepository userRepository;

    public List<String> topics() {
        return ContactTopics.ALL;
    }

    /**
     * Registra uma mensagem de contato. {@code userEmail} (do JWT, quando logado) associa a
     * mensagem ao usuário; é opcional — a página é pública.
     */
    @Transactional
    public void submit(ContactRequest req, String userEmail) {
        if (!ContactTopics.isValid(req.topic())) {
            throw BusinessException.badRequest("Tema inválido. Escolha um dos temas disponíveis.");
        }

        ContactMessage msg = new ContactMessage();
        msg.setName(req.name().trim());
        msg.setEmail(req.email().trim());
        msg.setTopic(req.topic().trim());
        msg.setMessage(req.message().trim());
        msg.setStatus(ContactMessage.STATUS_PENDING);

        if (userEmail != null) {
            userRepository.findByEmail(userEmail).ifPresent(u -> msg.setUserId(u.getId()));
        }

        Instant now = Instant.now();
        msg.setCreatedAt(now);
        msg.setUpdatedAt(now);
        repository.save(msg);

        log.info("event=contact_message_received topic=\"{}\" fromUser={}", msg.getTopic(), msg.getUserId() != null);
    }
}
