package com.platform.shared.repository;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FeatureLimitRepository extends JpaRepository<FeatureLimitRepository.FeatureLimit, FeatureLimitRepository.FeatureLimitId> {

    Optional<FeatureLimit> findByPlanIdAndFeatureKey(String planId, String featureKey);

    @Entity
    @Table(name = "feature_limits")
    @Getter @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @IdClass(FeatureLimitId.class)
    class FeatureLimit {
        @Id
        @Column(name = "plan_id")
        private String planId;

        @Id
        @Column(name = "feature_key")
        private String featureKey;

        @Column(name = "int_value")
        private Integer intValue;

        @Column(name = "bool_value")
        private Boolean boolValue;
    }

    @Getter @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    class FeatureLimitId implements java.io.Serializable {
        private String planId;
        private String featureKey;
    }
}
