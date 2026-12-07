package com.platform.modules.admin.repository;

import com.platform.modules.admin.entity.ProvaUpload;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ProvaUploadRepository extends JpaRepository<ProvaUpload, UUID> {

    List<ProvaUpload> findAllByOrderByCreatedAtDesc();

    List<ProvaUpload> findByStatusOrderByCreatedAtDesc(String status);

    List<ProvaUpload> findByExamId(UUID examId);
}
