package com.platform.modules.profile;

import com.platform.modules.profile.dto.ChangePasswordRequest;
import com.platform.modules.profile.dto.ChangePasswordResponse;
import com.platform.modules.profile.dto.EmailChangeConfirmRequest;
import com.platform.modules.profile.dto.EmailChangeRequest;
import com.platform.modules.profile.dto.EmailChangeResponse;
import com.platform.modules.profile.dto.OnboardingRequest;
import com.platform.modules.profile.dto.SetSectionRequest;
import com.platform.modules.profile.dto.UpdateProfileRequest;
import com.platform.modules.profile.dto.UserPreferencesRequest;
import com.platform.modules.profile.dto.UserPreferencesResponse;
import com.platform.modules.profile.dto.UserProfileResponse;
import com.platform.modules.push.PushTokenService;
import com.platform.modules.push.dto.RegisterPushTokenRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
@Tag(name = "Profile", description = "Perfil do usuário autenticado")
@SecurityRequirement(name = "bearerAuth")
public class ProfileController {

    private final ProfileService profileService;
    private final AvatarService avatarService;
    private final UserPreferencesService userPreferencesService;
    private final AccountService accountService;
    private final PushTokenService pushTokenService;

    @GetMapping
    @Operation(summary = "Buscar perfil do usuário autenticado")
    public ResponseEntity<UserProfileResponse> getProfile(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(profileService.getProfile(user.getUsername()));
    }

    @DeleteMapping
    @Operation(summary = "Excluir a conta do usuário autenticado (irreversível)")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal UserDetails user) {
        accountService.deleteAccount(user.getUsername());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/accept-terms")
    @Operation(summary = "Registrar aceite dos Termos de Uso (versão vigente)")
    public ResponseEntity<UserProfileResponse> acceptTerms(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(profileService.acceptTerms(user.getUsername()));
    }

    @PatchMapping
    @Operation(summary = "Atualizar nome do usuário")
    public ResponseEntity<UserProfileResponse> updateProfile(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(profileService.updateProfile(user.getUsername(), request));
    }

    @PatchMapping("/password")
    @Operation(summary = "Alterar senha do usuário autenticado")
    public ResponseEntity<ChangePasswordResponse> changePassword(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody ChangePasswordRequest request
    ) {
        return ResponseEntity.ok(profileService.changePassword(user.getUsername(), request));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Enviar/atualizar foto de perfil (JPEG, PNG ou WebP, máx 1MB). "
        + "templateId = ícone da coleção sendo aplicado (precisa estar liberado)")
    public ResponseEntity<Map<String, String>> uploadAvatar(
        @AuthenticationPrincipal UserDetails user,
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "templateId", required = false) String templateId
    ) {
        avatarService.upload(user.getUsername(), file, templateId);
        return ResponseEntity.ok(Map.of("message", "Foto atualizada."));
    }

    @GetMapping("/avatar")
    @Operation(summary = "Buscar foto de perfil do usuário autenticado")
    public ResponseEntity<byte[]> getAvatar(@AuthenticationPrincipal UserDetails user) {
        UserAvatar avatar = avatarService.get(user.getUsername());
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(avatar.getContentType()))
            .cacheControl(CacheControl.noCache())
            .body(avatar.getData());
    }

    @GetMapping("/preferences")
    @Operation(summary = "Buscar preferências do usuário (defaults se nunca salvas)")
    public ResponseEntity<UserPreferencesResponse> getPreferences(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(userPreferencesService.getPreferences(user.getUsername()));
    }

    @PutMapping("/preferences")
    @Operation(summary = "Salvar preferências do usuário (upsert)")
    public ResponseEntity<UserPreferencesResponse> updatePreferences(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody UserPreferencesRequest request
    ) {
        return ResponseEntity.ok(userPreferencesService.updatePreferences(user.getUsername(), request));
    }

    @PutMapping("/onboarding")
    @Operation(summary = "Coleta de perfil pós-cadastro (área e tipo de prova preferidos)")
    public ResponseEntity<UserPreferencesResponse> saveOnboarding(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody OnboardingRequest request
    ) {
        return ResponseEntity.ok(userPreferencesService.saveOnboarding(user.getUsername(), request));
    }

    @PutMapping("/section")
    @Operation(summary = "Trocar a seção de estudo (módulo) — isola a Trilha de progresso")
    public ResponseEntity<UserPreferencesResponse> setSection(
        @AuthenticationPrincipal UserDetails user,
        @RequestBody SetSectionRequest request
    ) {
        return ResponseEntity.ok(
            userPreferencesService.setSection(user.getUsername(), request.section()));
    }

    @PostMapping("/roleta-tutorial-seen")
    @Operation(summary = "Marca o tutorial guiado da roleta como já exibido")
    public ResponseEntity<UserPreferencesResponse> markRoletaTutorialSeen(
        @AuthenticationPrincipal UserDetails user
    ) {
        return ResponseEntity.ok(userPreferencesService.markRoletaTutorialSeen(user.getUsername()));
    }

    @PostMapping("/push-token")
    @Operation(summary = "Registrar token de push (FCM/APNs) do dispositivo — app mobile")
    public ResponseEntity<Map<String, Boolean>> registerPushToken(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody RegisterPushTokenRequest request
    ) {
        pushTokenService.register(user.getUsername(), request);
        return ResponseEntity.ok(Map.of("registered", true));
    }

    @PostMapping("/email-change-request")
    @Operation(summary = "Solicitar alteração de e-mail — envia link para o novo endereço")
    public ResponseEntity<EmailChangeResponse> requestEmailChange(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody EmailChangeRequest request
    ) {
        return ResponseEntity.ok(profileService.requestEmailChange(user.getUsername(), request));
    }

    @PostMapping("/email-change-confirm")
    @Operation(summary = "Confirmar alteração de e-mail via token (público)")
    public ResponseEntity<EmailChangeResponse> confirmEmailChange(
        @Valid @RequestBody EmailChangeConfirmRequest request
    ) {
        return ResponseEntity.ok(profileService.confirmEmailChange(request));
    }
}
