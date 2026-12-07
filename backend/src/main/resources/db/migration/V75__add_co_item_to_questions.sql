-- CO_ITEM do INEP (chave de ligação com os parâmetros TRI dos microdados).
-- Antes, o fluxo "JSON x TRI ENEM" sobrescrevia o question_code pelo CO_ITEM para casar a
-- calibração — o que descartava o questionCode original legível. Agora o CO_ITEM vive nesta
-- coluna própria, o question_code/source_question_code preservam o código original do JSON e o
-- import de parâmetros TRI (AdminTriService) passa a casar por co_item (com fallback ao
-- question_code para as provas antigas, já importadas com question_code = CO_ITEM).
ALTER TABLE questions ADD COLUMN co_item VARCHAR(100);
