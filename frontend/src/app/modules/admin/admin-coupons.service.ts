import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Cupom, CupomTipo } from './admin.models';

/** Payload de criação de cupom (validade em 'YYYY-MM-DD'). */
export interface CreateCouponPayload {
  code: string;
  type: CupomTipo;
  value: number;
  maxUses: number;
  validUntil: string;
}

/** Cliente HTTP da Área do Administrador — Cupons (/api/admin/coupons). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminCouponsService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/coupons`;

  /** GET lista de cupons (mais recentes primeiro). */
  list(): Observable<Cupom[]> {
    return this.http.get<Cupom[]>(this.base);
  }

  /** POST cria um cupom (o backend normaliza o código para maiúsculas). */
  create(payload: CreateCouponPayload): Observable<Cupom> {
    return this.http.post<Cupom>(this.base, payload);
  }

  /** DELETE remove um cupom pelo código. */
  remove(code: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${encodeURIComponent(code)}`);
  }
}
