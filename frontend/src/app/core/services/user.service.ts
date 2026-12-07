import { Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, from, switchMap, tap } from 'rxjs';
import { AvatarCollection, ChangePasswordRequest, OnboardingRequest, UpdateProfileRequest, UserPreferences, UserProfile } from '../models/user.model';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class UserService {

  private readonly base = `${environment.apiUrl}/users/me`;

  currentProfile = signal<UserProfile | null>(null);

  /** Object URL da foto de perfil (carregada autenticada via HttpClient). */
  avatarUrl = signal<string | null>(null);

  constructor(private http: HttpClient) {}

  loadProfile(): Observable<UserProfile> {
    return this.http.get<UserProfile>(this.base).pipe(
      tap(profile => {
        this.currentProfile.set(profile);
        if (profile.hasAvatar && !this.avatarUrl()) {
          this.loadAvatar();
        }
      })
    );
  }

  getProfile(): Observable<UserProfile> {
    return this.loadProfile();
  }

  updateProfile(payload: UpdateProfileRequest): Observable<UserProfile> {
    return this.http.patch<UserProfile>(this.base, payload).pipe(
      tap(profile => this.currentProfile.set(profile))
    );
  }

  /**
   * A troca de senha encerra todas as sessões no servidor e devolve um par novo de tokens para
   * manter só esta conectada (campos opcionais por compatibilidade).
   */
  changePassword(payload: ChangePasswordRequest): Observable<{ message: string; accessToken?: string; refreshToken?: string }> {
    return this.http.patch<{ message: string; accessToken?: string; refreshToken?: string }>(`${this.base}/password`, payload);
  }

  /** Exclui a conta do usuário autenticado (irreversível). */
  deleteAccount(): Observable<void> {
    return this.http.delete<void>(this.base);
  }

  /** Registra o aceite dos Termos de Uso (versão vigente) e atualiza o perfil em memória. */
  acceptTerms(): Observable<UserProfile> {
    return this.http.post<UserProfile>(`${this.base}/accept-terms`, {}).pipe(
      tap(profile => this.currentProfile.set(profile))
    );
  }

  requestEmailChange(data: { newEmail: string; currentPassword: string }): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${this.base}/email-change-request`, data);
  }

  confirmEmailChange(token: string): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${this.base}/email-change-confirm`, { token });
  }

  // ── Avatar ──────────────────────────────────────────────────────────────────

  /** Coleção de ícones: liberados (iniciais + ganhos) e bloqueados com "como ganhar". */
  getAvatarCollection(): Observable<AvatarCollection> {
    return this.http.get<AvatarCollection>(`${this.base}/avatars`);
  }

  /** @param templateId ícone da coleção sendo aplicado — o servidor recusa (403) ícone bloqueado. */
  uploadAvatar(file: File, templateId?: string): Observable<{ message: string }> {
    const form = new FormData();
    form.append('file', file);
    if (templateId) form.append('templateId', templateId);
    return this.http.post<{ message: string }>(`${this.base}/avatar`, form).pipe(
      tap(() => this.loadAvatar())
    );
  }

  /**
   * Aplica um avatar de template: rasteriza o asset (SVG/PNG/WebP) em um WebP
   * quadrado de tamanho controlado e o envia pelo mesmo endpoint de foto de perfil.
   * Garante formato válido (magic bytes WebP) e tamanho bem abaixo do limite de 1 MB,
   * independente do arquivo de origem.
   */
  uploadTemplateAvatar(assetUrl: string, id: string): Observable<{ message: string }> {
    return from(this.assetToFile(assetUrl, id)).pipe(
      switchMap(file => this.uploadAvatar(file, id))
    );
  }

  private async assetToFile(url: string, id: string): Promise<File> {
    const SIZE = 512;
    const img = await this.loadImage(url);
    const canvas = document.createElement('canvas');
    canvas.width = SIZE;
    canvas.height = SIZE;
    const ctx = canvas.getContext('2d');
    if (!ctx) throw new Error('Não foi possível processar a imagem.');

    const iw = img.naturalWidth || img.width || SIZE;
    const ih = img.naturalHeight || img.height || SIZE;
    const scale = Math.min(SIZE / iw, SIZE / ih);
    const w = iw * scale;
    const h = ih * scale;
    ctx.drawImage(img, (SIZE - w) / 2, (SIZE - h) / 2, w, h);

    const blob = await this.canvasToBlob(canvas);
    const ext = blob.type === 'image/png' ? 'png' : 'webp';
    return new File([blob], `${id}.${ext}`, { type: blob.type });
  }

  private loadImage(url: string): Promise<HTMLImageElement> {
    return new Promise((resolve, reject) => {
      const img = new Image();
      img.crossOrigin = 'anonymous';
      img.onload = () => resolve(img);
      img.onerror = () => reject(new Error('Não foi possível carregar o avatar.'));
      img.src = url;
    });
  }

  /** Exporta o canvas como WebP, caindo para PNG se o navegador não suportar WebP. */
  private canvasToBlob(canvas: HTMLCanvasElement): Promise<Blob> {
    return new Promise((resolve, reject) => {
      canvas.toBlob(
        blob => {
          if (blob) return resolve(blob);
          canvas.toBlob(
            png => (png ? resolve(png) : reject(new Error('Falha ao gerar a imagem.'))),
            'image/png'
          );
        },
        'image/webp',
        0.9
      );
    });
  }

  /** Busca a foto como blob (o interceptor injeta o JWT) e expõe como object URL. */
  loadAvatar(): void {
    this.http.get(`${this.base}/avatar`, { responseType: 'blob' }).subscribe({
      next: blob => {
        const previous = this.avatarUrl();
        if (previous) URL.revokeObjectURL(previous);
        this.avatarUrl.set(URL.createObjectURL(blob));
      },
      error: () => this.avatarUrl.set(null),
    });
  }

  // ── Preferências ────────────────────────────────────────────────────────────

  getPreferences(): Observable<UserPreferences> {
    return this.http.get<UserPreferences>(`${this.base}/preferences`);
  }

  /** Catálogo de seções de estudo (PD-3) — `available` indica se há conteúdo (senão, módulo bloqueado). */
  getSections(): Observable<{ id: string; label: string; available: boolean }[]> {
    return this.http.get<{ id: string; label: string; available: boolean }[]>(`${environment.apiUrl}/sections`);
  }

  savePreferences(prefs: UserPreferences): Observable<UserPreferences> {
    return this.http.put<UserPreferences>(`${this.base}/preferences`, prefs);
  }

  /** Coleta de perfil pós-cadastro (área + tipo de prova preferidos). Marca o onboarding como feito. */
  saveOnboarding(payload: OnboardingRequest): Observable<UserPreferences> {
    return this.http.put<UserPreferences>(`${this.base}/onboarding`, payload);
  }

  /** Marca o tutorial guiado da roleta como já exibido. */
  markRoletaTutorialSeen(): Observable<UserPreferences> {
    return this.http.post<UserPreferences>(`${this.base}/roleta-tutorial-seen`, {});
  }

  /** Troca a seção de estudo (módulo) — isola a Trilha de progresso para a seção escolhida. */
  setSection(section: string): Observable<UserPreferences> {
    return this.http.put<UserPreferences>(`${this.base}/section`, { section });
  }
}
