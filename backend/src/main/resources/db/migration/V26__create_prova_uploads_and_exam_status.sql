-- Status de publicação das provas: controla a visibilidade para o aluno.
-- Provas já existentes ficam PUBLISHED (default) para continuarem visíveis nos simulados.
ALTER TABLE exams ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED';
ALTER TABLE exams
    ADD CONSTRAINT chk_exam_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'SCHEDULED'));

CREATE INDEX idx_exams_status ON exams(status);

COMMENT ON COLUMN exams.status IS 'Visibilidade: DRAFT (rascunho) | PUBLISHED (visível ao aluno) | SCHEDULED (agendada).';

-- Log de uploads de provas pelo admin (uma linha por arquivo enviado).
-- status livre (VARCHAR sem CHECK): além de DRAFT/PUBLISHED/SCHEDULED, registra
-- REVIEW_REQUIRED (PDF sem extração automática) e ERROR (falha de parsing).
CREATE TABLE prova_uploads (
    upload_id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id            UUID REFERENCES exams(exam_id) ON DELETE SET NULL,
    file_name          VARCHAR(255) NOT NULL,
    file_type          VARCHAR(10)  NOT NULL,
    exam_name          VARCHAR(255) NOT NULL,
    questions_detected INTEGER      NOT NULL DEFAULT 0,
    images_detected    INTEGER      NOT NULL DEFAULT 0,
    status             VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    uploaded_by        VARCHAR(255),
    error_message      TEXT,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_prova_uploads_created_at ON prova_uploads(created_at DESC);
CREATE INDEX idx_prova_uploads_status     ON prova_uploads(status);

COMMENT ON TABLE prova_uploads IS 'Histórico de uploads de provas pelo admin; exam_id NULL = upload sem prova criada (ex: PDF).';
COMMENT ON COLUMN prova_uploads.file_type IS 'Extensão do arquivo enviado: json | pdf.';
COMMENT ON COLUMN prova_uploads.status IS 'DRAFT | PUBLISHED | SCHEDULED | REVIEW_REQUIRED | ERROR.';
