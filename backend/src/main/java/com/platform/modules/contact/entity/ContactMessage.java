package com.platform.modules.contact.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Mensagem de "Fale Conosco" enviada por um usuário (logado ou não) e respondida pelo admin. */
@Entity
@Table(name = "contact_messages")
@Getter @Setter @NoArgsConstructor
public class ContactMessage {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_ANSWERED = "ANSWERED";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "message_id")
    private UUID id;

    /** Usuário logado que enviou (NULL se anônimo / conta excluída). */
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "topic", nullable = false)
    private String topic;

    @Column(name = "message", nullable = false, length = 4000)
    private String message;

    @Column(name = "status", nullable = false)
    private String status = STATUS_PENDING;

    @Column(name = "reply")
    private String reply;

    @Column(name = "replied_by")
    private String repliedBy;

    @Column(name = "replied_at")
    private Instant repliedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
