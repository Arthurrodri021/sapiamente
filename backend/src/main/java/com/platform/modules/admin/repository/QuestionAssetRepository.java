package com.platform.modules.admin.repository;

import com.platform.modules.admin.entity.QuestionAsset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface QuestionAssetRepository extends JpaRepository<QuestionAsset, UUID> {

    Optional<QuestionAsset> findByStorageKey(String storageKey);

    List<QuestionAsset> findByProvaUploadId(UUID provaUploadId);
}
