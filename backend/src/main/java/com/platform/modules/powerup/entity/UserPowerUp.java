package com.platform.modules.powerup.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.util.UUID;

/** Inventário: quantidade acumulável de um power-up para um usuário (compartilhado entre trilhas). */
@Entity
@Table(name = "user_power_ups")
@IdClass(UserPowerUp.Id.class)
@Getter @Setter @NoArgsConstructor
public class UserPowerUp {

    @jakarta.persistence.Id
    @Column(name = "user_id")
    private UUID userId;

    @jakarta.persistence.Id
    @Column(name = "power_up_code")
    private String powerUpCode;

    @Column(name = "quantity", nullable = false)
    private int quantity = 0;

    public UserPowerUp(UUID userId, String powerUpCode, int quantity) {
        this.userId = userId;
        this.powerUpCode = powerUpCode;
        this.quantity = quantity;
    }

    @Getter @Setter @NoArgsConstructor
    public static class Id implements Serializable {
        private UUID userId;
        private String powerUpCode;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Id id)) return false;
            return java.util.Objects.equals(userId, id.userId)
                && java.util.Objects.equals(powerUpCode, id.powerUpCode);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(userId, powerUpCode);
        }
    }
}
