import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AdminUser, AdminUserPlan, AdminUserPlatform, AdminUserStatus } from './admin.models';

/** Linha de usuário como o backend devolve (ids reais de plano, status canônico). */
interface UserAdminResponse {
  id: string;
  name: string;
  email: string;
  /** id real do plano: 'free' | 'premium-monthly' | 'premium-annual'. */
  plan: string;
  /** canônico: 'ACTIVE' | 'PENDING' | 'INACTIVE' | 'CANCELLED'. */
  status: string;
  /** 'YYYY-MM-DD' ou null quando nunca assinou um plano pago. */
  lastPaymentDate: string | null;
  lastPaymentValue: number | null;
  /** 'YYYY-MM-DD' ou null quando free / sem expiração (concessão manual). */
  planExpiresAt: string | null;
  /** 'APP' | 'WEB_MOBILE' | 'WEB_DESKTOP' ou null quando ainda não há registro. */
  lastPlatform?: string | null;
  lastPlatformAt?: string | null;
  platforms?: string[];
  /** Momento do cadastro (ISO). */
  createdAt?: string | null;
  signupSource?: string | null;
  signupMedium?: string | null;
  signupCampaign?: string | null;
  signupReferrer?: string | null;
}

/** plataforma canônica (backend) → código do admin; desconhecida = null. */
function toUiPlatform(p: string | null | undefined): AdminUserPlatform | null {
  switch (p) {
    case 'APP':         return 'app';
    case 'WEB_MOBILE':  return 'web_mobile';
    case 'WEB_DESKTOP': return 'web_desktop';
    default:            return null;
  }
}

/** id real do plano (backend) → código exibido no admin. */
function toUiPlan(planId: string): AdminUserPlan {
  switch (planId) {
    case 'premium-monthly': return 'pro';
    case 'premium-annual':  return 'anual';
    default:                return 'free';
  }
}

/** código do admin → id real do plano (backend). */
function toBackendPlan(plan: AdminUserPlan): string {
  switch (plan) {
    case 'pro':   return 'premium-monthly';
    case 'anual': return 'premium-annual';
    default:      return 'free';
  }
}

/** status canônico (backend) → status exibido no admin. */
function toUiStatus(status: string): AdminUserStatus {
  switch (status) {
    case 'PENDING':   return 'pendente';
    case 'INACTIVE':  return 'inativo';
    case 'CANCELLED': return 'cancelado';
    default:          return 'ativo';
  }
}

/** Formata o valor em reais (ex.: 19.9 → 'R$ 19,90'); '—' quando nulo. */
function toBrl(value: number | null): string {
  if (value == null) return '—';
  return `R$ ${value.toFixed(2).replace('.', ',')}`;
}

/** Mapeia a resposta do backend para o modelo de UI usado pela tabela. */
function toAdminUser(r: UserAdminResponse): AdminUser {
  return {
    id: r.id,
    name: r.name,
    email: r.email,
    plan: toUiPlan(r.plan),
    status: toUiStatus(r.status),
    pay: r.lastPaymentDate ?? '—',
    value: toBrl(r.lastPaymentValue),
    expires: r.planExpiresAt ?? '—',
    lastPlatform: toUiPlatform(r.lastPlatform),
    lastPlatformAt: r.lastPlatformAt ?? null,
    platforms: (r.platforms ?? [])
      .map(toUiPlatform)
      .filter((p): p is AdminUserPlatform => p !== null),
    createdAt: r.createdAt ?? null,
    signupSource: r.signupSource ?? null,
    signupMedium: r.signupMedium ?? null,
    signupCampaign: r.signupCampaign ?? null,
    signupReferrer: r.signupReferrer ?? null,
  };
}

/** Cliente HTTP da Área do Administrador — Usuários (/api/admin/users). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminUsersService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/users`;

  /** GET lista de usuários (mapeada para o modelo da tabela). */
  list(): Observable<AdminUser[]> {
    return this.http.get<UserAdminResponse[]>(this.base).pipe(map(rows => rows.map(toAdminUser)));
  }

  /**
   * PATCH altera o plano manualmente (sem cobrança). O backend registra a auditoria
   * (quem, de→para, motivo) via log estruturado. `expiresAt` ('YYYY-MM-DD', opcional)
   * define a expiração da cortesia em planos pagos.
   */
  changePlan(id: string, plan: AdminUserPlan, reason: string, expiresAt?: string): Observable<AdminUser> {
    const body: { plan: string; reason: string; expiresAt?: string } = { plan: toBackendPlan(plan), reason };
    if (expiresAt) body.expiresAt = expiresAt;
    return this.http.patch<UserAdminResponse>(`${this.base}/${id}/plan`, body).pipe(map(toAdminUser));
  }

  /**
   * PATCH altera o status da conta. `inativo` SUSPENDE a conta (bloqueia login e revoga
   * sessões); `ativo` reativa. Pendente/Cancelado vêm da assinatura e não são setáveis aqui.
   */
  changeStatus(id: string, status: 'ativo' | 'inativo', reason?: string): Observable<AdminUser> {
    const backend = status === 'inativo' ? 'INACTIVE' : 'ACTIVE';
    return this.http
      .patch<UserAdminResponse>(`${this.base}/${id}/status`, { status: backend, reason: reason ?? null })
      .pipe(map(toAdminUser));
  }
}
