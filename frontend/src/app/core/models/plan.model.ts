export interface Plan {
  id: string;
  name: string;
  price: number;
  billingCycle: 'NONE' | 'MONTHLY' | 'ANNUAL';
  features: string[];
  /** Produto de assinatura no Google Play (usado pelo app Android). */
  googleProductId?: string | null;
}

export interface CheckoutRequest {
  planId: string;
  provider: string;
  couponCode?: string;
}

/** Preview de um cupom válido (o preço com desconto é calculado no cliente). */
export type CouponType = 'DISCOUNT' | 'COINS' | 'PREMIUM_DAYS' | 'HEARTS' | 'FREE_SIMULADO';

export interface CouponPreview {
  code: string;
  type: CouponType;
  value: number;
  discountPct: number;
  validUntil: string;
}

export interface CouponRedeemResponse {
  code: string;
  type: CouponType;
  value: number;
  message: string;
  premiumUntil: string | null;
}

export interface CheckoutResponse {
  checkoutUrl: string;
  provider: string;
}

export interface SubscriptionStatus {
  subscriptionId: string | null;
  planId: string;
  billingCycle: string;
  status: 'ACTIVE' | 'CANCELLED' | 'PAST_DUE' | 'PENDING' | 'INACTIVE' | 'NONE';
  startsAt: string | null;
  expiresAt: string | null;
  /** Onde a assinatura foi feita (ASAAS, GOOGLE_PLAY, ADMIN...). GOOGLE_PLAY é gerenciada na Play Store. */
  provider?: string | null;
}
