-- Estado do popup de datas de prova POR USUÁRIO (antes ficava no navegador — e um navegador pode
-- ser usado por várias contas). last_seen_date: dia em que o aluno fechou o popup (aparece 1x/dia);
-- snooze_until: "Agora não" sem provas escolhidas adia a pergunta até essa data.
CREATE TABLE exam_popup_state (
    user_id         UUID PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    last_seen_date  DATE,
    snooze_until    DATE,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

COMMENT ON TABLE exam_popup_state IS 'Quando o aluno viu/adiou o popup de datas de prova (1x por dia, por usuário).';
