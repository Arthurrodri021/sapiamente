import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Plan, CheckoutRequest, CheckoutResponse, SubscriptionStatus, CouponPreview, CouponRedeemResponse } from '../models/plan.model';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class PlansService {

  private readonly base = `${environment.apiUrl}`;

  constructor(private http: HttpClient) {}

  listPlans(): Observable<Plan[]> {
    return this.http.get<Plan[]>(`${this.base}/plans`);
  }

  createCheckout(payload: CheckoutRequest): Observable<CheckoutResponse> {
    return this.http.post<CheckoutResponse>(`${this.base}/billing/checkout`, payload);
  }

  /** Valida um cupom e retorna o desconto (preview). Erro HTTP = cupom inválido/expirado/esgotado. */
  validateCoupon(code: string): Observable<CouponPreview> {
    return this.http.get<CouponPreview>(`${this.base}/billing/coupons/${encodeURIComponent(code)}`);
  }

  /** Resgata um cupom de benefício direto (moedas, Premium, corações, simulado grátis). */
  redeemCoupon(code: string): Observable<CouponRedeemResponse> {
    return this.http.post<CouponRedeemResponse>(
      `${this.base}/billing/coupons/${encodeURIComponent(code)}/redeem`, {});
  }

  getSubscriptionStatus(): Observable<SubscriptionStatus> {
    return this.http.get<SubscriptionStatus>(`${this.base}/billing/subscription`);
  }

  cancelSubscription(subscriptionId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/billing/subscription/${subscriptionId}`);
  }

  listCoinPackages(): Observable<CoinPackage[]> {
    return this.http.get<CoinPackage[]>(`${this.base}/coin-packages`);
  }

  buyCoins(packageCode: string): Observable<CoinCheckoutResponse> {
    return this.http.post<CoinCheckoutResponse>(`${this.base}/billing/coins/checkout`, { packageCode });
  }
}

export interface CoinPackage {
  code: string;
  name: string;
  coins: number;
  bonus: number;
  total: number;
  price: number;
}

export interface CoinCheckoutResponse {
  status: 'CREDITED' | 'PENDING';
  checkoutUrl: string | null;
  provider: string;
  coinsCredited: number;
  newBalance: number | null;
}
