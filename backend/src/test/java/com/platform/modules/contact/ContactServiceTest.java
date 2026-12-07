package com.platform.modules.contact;

import com.platform.modules.contact.dto.ContactRequest;
import com.platform.modules.contact.entity.ContactMessage;
import com.platform.modules.contact.repository.ContactMessageRepository;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ContactServiceTest {

    @Mock ContactMessageRepository repository;
    @Mock UserRepository userRepository;
    @InjectMocks ContactService service;

    private ContactRequest req(String topic) {
        return new ContactRequest("Ana Silva", "ana@x.com", topic, "Olá, tenho uma dúvida.");
    }

    @Test
    void topics_returnsFullList() {
        assertThat(service.topics()).contains("Dúvida geral", "Outro").isEqualTo(ContactTopics.ALL);
    }

    @Test
    void submit_anonymous_savesPendingWithoutUser() {
        service.submit(req("Dúvida geral"), null);

        ArgumentCaptor<ContactMessage> captor = ArgumentCaptor.forClass(ContactMessage.class);
        verify(repository).save(captor.capture());
        ContactMessage saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(ContactMessage.STATUS_PENDING);
        assertThat(saved.getTopic()).isEqualTo("Dúvida geral");
        assertThat(saved.getEmail()).isEqualTo("ana@x.com");
        assertThat(saved.getUserId()).isNull();
        verifyNoInteractions(userRepository);
    }

    @Test
    void submit_loggedUser_associatesUserId() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));

        service.submit(req("Sugestão/Feedback"), "ana@x.com");

        ArgumentCaptor<ContactMessage> captor = ArgumentCaptor.forClass(ContactMessage.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(userId);
    }

    @Test
    void submit_invalidTopic_isBadRequest() {
        assertThatThrownBy(() -> service.submit(req("Tema inexistente"), null))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(repository, never()).save(any());
    }
}
