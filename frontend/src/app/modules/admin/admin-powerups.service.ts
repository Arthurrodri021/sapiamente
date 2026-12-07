import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AdminPowerUp } from './admin.models';

/** Payload de criação/edição de power-up. */
export interface PowerUpPayload {
  code: string;
  name: string;
  description: string | null;
  icon: string | null;
  rarity: string;
  weight: number;
  freeOnly: boolean;
  active: boolean;
  position: number;
}

/** Cliente HTTP do catálogo de power-ups (/api/admin/powerups). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminPowerUpsService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/powerups`;

  list(): Observable<AdminPowerUp[]> {
    return this.http.get<AdminPowerUp[]>(this.base);
  }

  create(payload: PowerUpPayload): Observable<AdminPowerUp> {
    return this.http.post<AdminPowerUp>(this.base, payload);
  }

  update(code: string, payload: Omit<PowerUpPayload, 'code'>): Observable<AdminPowerUp> {
    return this.http.put<AdminPowerUp>(`${this.base}/${encodeURIComponent(code)}`, payload);
  }

  remove(code: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${encodeURIComponent(code)}`);
  }

  setActive(code: string, active: boolean): Observable<AdminPowerUp> {
    return this.http.patch<AdminPowerUp>(`${this.base}/${encodeURIComponent(code)}/active`, { active });
  }
}
