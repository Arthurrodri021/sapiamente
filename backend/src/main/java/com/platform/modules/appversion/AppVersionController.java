package com.platform.modules.appversion;

import com.platform.modules.appversion.dto.AppVersionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controle de versão do app mobile. Público (chamado na abertura do app, antes do login).
 * O app envia a sua versão e a plataforma; o backend responde se a atualização é obrigatória.
 */
@RestController
@RequestMapping("/api/app")
@RequiredArgsConstructor
@Tag(name = "App mobile", description = "Controle de versão / force update do app")
public class AppVersionController {

    private final AppVersionService service;

    @GetMapping("/version")
    @Operation(summary = "Checar versão mínima do app (force update gate)")
    public AppVersionResponse version(
        @RequestParam(required = false, defaultValue = "android") String platform,
        @RequestParam(required = false) String version
    ) {
        return service.check(platform, version);
    }
}
