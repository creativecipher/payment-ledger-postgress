import { Injectable, computed, signal } from '@angular/core';

/** The claims customer-service puts in its token (JwtGeneratorUtil in the backend). */
export interface TokenClaims {
  sub: string;
  customerId: number;
  /** Seconds since 1970 */
  exp: number;
}

const TOKEN_KEY = 'payment-ledger.token';

/**
 * Holds the signed-in session. The token is kept in sessionStorage, so it survives a page refresh
 * and is gone when the tab closes. The claims are read for display only: the gateway is what
 * checks the token.
 */
@Injectable({ providedIn: 'root' })
export class SessionStore {
  private readonly _token = signal<string | null>(null);
  private expiryTimer?: ReturnType<typeof setTimeout>;

  readonly token = this._token.asReadonly();
  readonly claims = computed(() => readClaims(this._token()));
  readonly customerId = computed(() => this.claims()?.customerId ?? null);
  readonly expiresAt = computed(() => {
    const exp = this.claims()?.exp;
    return exp ? new Date(exp * 1000) : null;
  });
  readonly isAuthenticated = computed(() => this.claims() !== null);

  /** Called when the token runs out while the app is open. */
  onExpired: () => void = () => undefined;

  constructor() {
    const saved = sessionStorage.getItem(TOKEN_KEY);
    if (saved && !this.start(saved)) this.clear();
  }

  /** Returns false when the token cannot be used. */
  start(token: string): boolean {
    const claims = readClaims(token);
    const msLeft = claims ? claims.exp * 1000 - Date.now() : 0;
    if (msLeft <= 0) return false;

    sessionStorage.setItem(TOKEN_KEY, token);
    this._token.set(token);
    clearTimeout(this.expiryTimer);
    this.expiryTimer = setTimeout(() => this.onExpired(), msLeft);
    return true;
  }

  /** A sleeping laptop can delay the timer, so guards ask for the time as well. */
  isActive(): boolean {
    const claims = this.claims();
    return claims !== null && claims.exp * 1000 > Date.now();
  }

  clear(): void {
    clearTimeout(this.expiryTimer);
    sessionStorage.removeItem(TOKEN_KEY);
    this._token.set(null);
  }
}

function readClaims(token: string | null): TokenClaims | null {
  try {
    const payload = token!.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const bytes = Uint8Array.from(atob(payload), (char) => char.charCodeAt(0));
    const claims = JSON.parse(new TextDecoder().decode(bytes));
    return Number.isFinite(claims.customerId) && Number.isFinite(claims.exp) ? claims : null;
  } catch {
    return null;
  }
}
