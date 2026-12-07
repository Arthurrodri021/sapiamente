import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export type SettingType = 'INT' | 'BOOL' | 'ENUM' | 'STRING';

export interface AppSetting {
  key: string;
  value: string;
  valueType: SettingType;
  description: string | null;
  updatedAt: string | null;
  updatedBy: string | null;
}

export interface SettingUpdate {
  key: string;
  value: string;
}

/** Parâmetros editáveis em runtime (app_settings) — Admin → Configurações. */
@Injectable({ providedIn: 'root' })
export class AdminSettingsService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/settings`;

  list(): Observable<AppSetting[]> {
    return this.http.get<AppSetting[]>(this.base);
  }

  update(updates: SettingUpdate[]): Observable<AppSetting[]> {
    return this.http.put<AppSetting[]>(this.base, updates);
  }
}
