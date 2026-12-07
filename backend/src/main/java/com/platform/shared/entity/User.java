package com.platform.shared.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "user_id")
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    /** Quando o usuário aceitou os Termos de Uso (NULL = ainda não aceitou). */
    @Column(name = "terms_accepted_at")
    private Instant termsAcceptedAt;

    /** Versão dos Termos que o usuário aceitou (ver {@code TermsPolicy.CURRENT_VERSION}). */
    @Column(name = "terms_version", length = 20)
    private String termsVersion;

    /** Origem do cadastro (utm_source / utm_medium / utm_campaign / domínio de referência). NULL = direto. */
    @Column(name = "signup_source", length = 100)
    private String signupSource;

    @Column(name = "signup_medium", length = 100)
    private String signupMedium;

    @Column(name = "signup_campaign", length = 150)
    private String signupCampaign;

    @Column(name = "signup_referrer", length = 255)
    private String signupReferrer;

    @Column(nullable = false)
    @Builder.Default
    private String status = "ACTIVE";

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
        name = "user_roles",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    @Builder.Default
    private Set<Role> roles = new HashSet<>();

    @OneToOne(mappedBy = "user", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private UserProgress progress;
}
