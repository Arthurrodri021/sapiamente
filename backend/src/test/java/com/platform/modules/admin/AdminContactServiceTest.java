package com.platform.modules.admin;

import com.platform.modules.contact.dto.ContactMessageResponse;
import com.platform.modules.contact.entity.ContactMessage;
import com.platform.modules.contact.repository.ContactMessageRepository;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminContactServiceTest {

    @Mock ContactMessageRepository repository;
    @Mock EmailProvider emailProvider;
    @InjectMocks AdminContactService service;

    private ContactMessage message(String status) {
        ContactMessage m = new ContactMessage();
        m.setId(UUID.randomUUID());
        m.setName("Ana");
        m.setEmail("ana@x.com");
        m.setTopic("Dúvida geral");
        m.setMessage("Tenho uma dúvida.");
        m.setStatus(status);
        m.setCreatedAt(Instant.now());
        return m;
    }

    @Test
    void list_noStatus_returnsAll() {
        when(repository.findAllByOrderByCreatedAtDesc())
            .thenReturn(List.of(message(ContactMessage.STATUS_PENDING)));

        List<ContactMessageResponse> out = service.list(null);

        assertThat(out).hasSize(1);
        assertThat(out.get(0).status()).isEqualTo("PENDING");
        verify(repository).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void list_withStatus_normalizesAndFilters() {
        when(repository.findByStatusOrderByCreatedAtDesc("ANSWERED"))
            .thenReturn(List.of(message(ContactMessage.STATUS_ANSWERED)));

        List<ContactMessageResponse> out = service.list("answered");

        assertThat(out).hasSize(1);
        verify(repository).findByStatusOrderByCreatedAtDesc("ANSWERED");
    }

    @Test
    void reply_marksAnsweredAndSendsEmail() {
        ContactMessage m = message(ContactMessage.STATUS_PENDING);
        when(repository.findById(m.getId())).thenReturn(Optional.of(m));

        ContactMessageResponse out = service.reply(m.getId(), "  Aqui está a resposta.  ", "admin@x.com");

        assertThat(out.status()).isEqualTo("ANSWERED");
        assertThat(out.reply()).isEqualTo("Aqui está a resposta.");
        assertThat(out.repliedBy()).isEqualTo("admin@x.com");
        assertThat(m.getStatus()).isEqualTo(ContactMessage.STATUS_ANSWERED);
        assertThat(m.getRepliedAt()).isNotNull();
        verify(repository).save(m);
        verify(emailProvider).sendContactReply(eq("ana@x.com"), eq("Ana"), eq("Dúvida geral"),
            eq("Tenho uma dúvida."), eq("Aqui está a resposta."));
    }

    @Test
    void reply_unknownMessage_isNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.reply(id, "resposta", "admin@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);

        verify(emailProvider, never()).sendContactReply(any(), any(), any(), any(), any());
    }

    @Test
    void countPending_delegatesToRepository() {
        when(repository.countByStatus(ContactMessage.STATUS_PENDING)).thenReturn(3L);
        assertThat(service.countPending()).isEqualTo(3L);
    }
}
