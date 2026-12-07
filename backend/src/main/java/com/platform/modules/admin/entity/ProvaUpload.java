package com.platform.modules.admin.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Registro de um upload de prova feito pelo admin (uma linha por arquivo).
 * exam_id nulo = upload que não gerou prova (ex.: PDF aguardando extração manual).
 */
@Entity
@Table(name = "prova_uploads")
@Getter @Setter @NoArgsConstructor
public class ProvaUpload {

    @Id
    @Column(name = "upload_id")
    private UUID uploadId;

    @Column(name = "exam_id")
    private UUID examId;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "file_type", nullable = false)
    private String fileType;

    @Column(name = "exam_name", nullable = false)
    private String examName;

    @Column(name = "questions_detected", nullable = false)
    private int questionsDetected;

    @Column(name = "images_detected", nullable = false)
    private int imagesDetected;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "uploaded_by")
    private String uploadedBy;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;
}
