package com.platform.modules.sections;

import com.platform.modules.sections.dto.SectionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Catálogo de seções de estudo (PD-3): alimenta a escolha no onboarding e o seletor de módulo da
 * Trilha. Público (sem dados sensíveis); a disponibilidade (há conteúdo?) vem do {@link SectionService}.
 */
@RestController
@RequestMapping("/api/sections")
@RequiredArgsConstructor
@Tag(name = "Seções", description = "Catálogo de seções de estudo (Vestibular, Concurso, OAB...)")
public class SectionController {

    private final SectionService sectionService;

    @GetMapping
    @Operation(summary = "Listar seções de estudo (com disponibilidade de conteúdo)")
    public List<SectionResponse> list() {
        return sectionService.list();
    }
}
