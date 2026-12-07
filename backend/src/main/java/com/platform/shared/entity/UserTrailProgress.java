package com.platform.shared.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_trail_progress")
@Getter @Setter @NoArgsConstructor
public class UserTrailProgress {

    @EmbeddedId
    private Id id;

    @Column(name = "state", nullable = false)
    private String state;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Embeddable
    @Getter @Setter @NoArgsConstructor
    public static class Id implements Serializable {
        @Column(name = "user_id") private UUID userId;
        @Column(name = "trail_node_id") private Integer trailNodeId;
    }
}
