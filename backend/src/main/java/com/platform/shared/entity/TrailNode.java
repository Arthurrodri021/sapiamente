package com.platform.shared.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "trail_nodes")
@Getter @Setter @NoArgsConstructor
public class TrailNode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trail_node_id")
    private Integer id;

    @Column(name = "code", nullable = false, unique = true)
    private String code;

    @Column(name = "label", nullable = false)
    private String label;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "exam_type", nullable = false)
    private String examType;

    @Column(name = "active", nullable = false)
    private boolean active;
}
