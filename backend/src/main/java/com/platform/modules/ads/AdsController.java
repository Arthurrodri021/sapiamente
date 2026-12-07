package com.platform.modules.ads;

import com.platform.modules.ads.dto.AdsConfigResponse;
import com.platform.modules.ads.dto.HeartsAdRewardResponse;
import com.platform.modules.ads.dto.HeartsAdStatusResponse;
import com.platform.modules.ads.dto.TrilhaRewardResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Anúncios: configuração pública (web e app — a landing também exibe anúncio) e a recompensa do
 * intersticial premiado da Trilha (autenticada).
 */
@RestController
@RequestMapping("/api/ads")
@RequiredArgsConstructor
@Tag(name = "Anúncios", description = "Liga-desliga e frequência dos anúncios (AdSense/AdMob)")
public class AdsController {

    private final AdsService adsService;

    @GetMapping("/config")
    @Operation(summary = "Configuração dos anúncios (flags efetivas + frequências)")
    public AdsConfigResponse config() {
        return adsService.config();
    }

    @PostMapping("/reward/trilha")
    @Operation(summary = "Creditar as moedas do intersticial premiado da Trilha (app, plano Free)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public TrilhaRewardResponse trilhaReward(@AuthenticationPrincipal UserDetails userDetails) {
        return adsService.grantTrilhaReward(userDetails.getUsername());
    }

    @GetMapping("/reward/hearts")
    @Operation(summary = "Situação do vídeo de corações (liberado ou quanto falta)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public HeartsAdStatusResponse heartsStatus(@AuthenticationPrincipal UserDetails userDetails) {
        return adsService.heartsAdStatus(userDetails.getUsername());
    }

    @PostMapping("/reward/hearts")
    @Operation(summary = "Creditar os corações do vídeo premiado (corações acabaram, plano Free)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public HeartsAdRewardResponse heartsReward(@AuthenticationPrincipal UserDetails userDetails) {
        return adsService.grantHeartsReward(userDetails.getUsername());
    }
}
