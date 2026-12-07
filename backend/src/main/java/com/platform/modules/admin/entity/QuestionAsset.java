package com.platform.modules.admin.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Imagem de questão armazenada no Cloudflare R2 (uma linha por objeto).
 * storage_key = caminho no bucket (ex.: {@code questions/CODE.jpg}); único => overwrite idempotente.
 * Serve para auditoria e para apagar os objetos do R2 ao excluir a prova.
 */
@Entity
@Table(name = "question_assets")
@Getter @Setter @NoArgsConstructor
public class QuestionAsset {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "prova_upload_id")
    private UUID provaUploadId;

    @Column(name = "storage_key", nullable = false, unique = true)
    private String storageKey;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "sha256")
    private String sha256;

    @Column(name = "created_at")
    private Instant createdAt;
}
