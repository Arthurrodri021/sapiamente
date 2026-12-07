package com.platform.shared.repository;

import com.platform.shared.entity.TrailNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TrailNodeRepository extends JpaRepository<TrailNode, Integer> {
    List<TrailNode> findByActiveTrueOrderByPositionAsc();
}
