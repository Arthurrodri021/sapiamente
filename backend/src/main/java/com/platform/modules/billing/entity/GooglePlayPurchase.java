package com.platform.modules.billing.entity;

import com.platform.shared.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

/** Compra de assinatura feita pelo Google Play Billing — uma linha por purchaseToken. */
@Entity
@Table(name = "google_play_purchases")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GooglePlayPurchase {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "purchase_id")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "purchase_token", nullable = false, unique = true)
    private String purchaseToken;

    @Column(name = "product_id", nullable = false)
    private String productId;

    @Column(name = "plan_id")
    private String planId;

    @Column(name = "order_id")
    private String orderId;

    @Column(name = "linked_purchase_token")
    private String linkedPurchaseToken;

    @Column(nullable = false)
    private String state;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean acknowledged;

    @Column(name = "test_purchase", nullable = false)
    private boolean testPurchase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subscription_id")
    private Subscription subscription;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
