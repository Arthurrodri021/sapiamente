package com.platform.modules.roleta.dto;

/**
 * @param restart true = "Recomeçar": abre um novo ciclo da trilha (progresso volta a 0% e as
 *                questões já feitas voltam a valer). Opcional — clientes antigos mandam só o trilhaId.
 */
public record StartSessionRequest(String trilhaId, Boolean restart) {

    public StartSessionRequest(String trilhaId) {
        this(trilhaId, null);
    }

    public boolean isRestart() {
        return Boolean.TRUE.equals(restart);
    }
}
