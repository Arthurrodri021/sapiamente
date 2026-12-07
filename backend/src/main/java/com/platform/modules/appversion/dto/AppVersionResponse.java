package com.platform.modules.appversion.dto;

/**
 * Resposta do controle de versão do app mobile (GET /api/app/version).
 *
 * @param platform            plataforma consultada (ex.: {@code android})
 * @param minSupportedVersion versão mínima aceita; abaixo disso o app deve bloquear
 * @param latestVersion       versão mais recente publicada (para sugestão de atualização)
 * @param updateUrl           link da loja para onde encaminhar a atualização
 * @param updateRequired      true quando a versão enviada é menor que {@code minSupportedVersion}
 * @param updateAvailable     true quando há versão mais nova que a enviada (atualização opcional)
 * @param message             mensagem a exibir na tela de atualização obrigatória
 */
public record AppVersionResponse(
    String platform,
    String minSupportedVersion,
    String latestVersion,
    String updateUrl,
    boolean updateRequired,
    boolean updateAvailable,
    String message
) {}
