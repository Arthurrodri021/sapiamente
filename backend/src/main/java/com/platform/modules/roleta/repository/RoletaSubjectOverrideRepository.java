package com.platform.modules.roleta.repository;

import com.platform.modules.roleta.entity.RoletaSubjectOverride;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RoletaSubjectOverrideRepository extends JpaRepository<RoletaSubjectOverride, String> {
}
