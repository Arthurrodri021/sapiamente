import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface AdminPlan {
  id: string;
  name: string;
  price: number;
  billingCycle: string;
  active: boolean;
}

export interface AdminCoinPack {
  id: string;
  code: string;
  name: string;
  coins: number;
  bonus: number;
  price: number;
  active: boolean;
  position: number;
}

export interface GrantResult {
  email: string;
  coins: number;
  lives: number;
}

/** Administração de economia: planos, pacotes de moedas e concessões (somente ADMIN). */
@Injectable({ providedIn: 'root' })
export class AdminEconomyService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin`;

  listPlans(): Observable<AdminPlan[]> {
    return this.http.get<AdminPlan[]>(`${this.base}/plans`);
  }

  updatePlan(id: string, body: Partial<Pick<AdminPlan, 'name' | 'price' | 'active'>>): Observable<AdminPlan> {
    return this.http.patch<AdminPlan>(`${this.base}/plans/${id}`, body);
  }

  listCoinPackages(): Observable<AdminCoinPack[]> {
    return this.http.get<AdminCoinPack[]>(`${this.base}/coin-packages`);
  }

  updateCoinPackage(
    id: string,
    body: Partial<Pick<AdminCoinPack, 'name' | 'coins' | 'bonus' | 'price' | 'active' | 'position'>>,
  ): Observable<AdminCoinPack> {
    return this.http.patch<AdminCoinPack>(`${this.base}/coin-packages/${id}`, body);
  }

  grant(body: { email: string; coins?: number; lives?: number }): Observable<GrantResult> {
    return this.http.post<GrantResult>(`${this.base}/users/grant`, body);
  }
}
