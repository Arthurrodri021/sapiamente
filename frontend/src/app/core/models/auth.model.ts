import type { SignupOrigin } from '../services/signup-origin.service';

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
  birthDate?: string; // formato yyyy-MM-dd
  acceptedTerms: boolean; // aceite obrigatório dos Termos de Uso
  origin?: SignupOrigin; // origem do cadastro (divulgação) — preenchida pelo AuthService
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserSummary;
}

export interface UserSummary {
  id: string;
  name: string;
  email: string;
  roles: string[];
  plan: 'FREE' | 'PREMIUM_MONTHLY' | 'PREMIUM_ANNUAL';
}
