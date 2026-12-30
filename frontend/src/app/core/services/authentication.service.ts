import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AppError, SERVER_MESSAGE } from '../errors/app-error';
import { ApiResponse } from '../models/api.models';
import {
  Customer,
  LoginRequest,
  RegistrationRequest,
  RegistrationResult,
} from '../models/customer.models';
import { AccountStore } from './account.store';
import { PaymentFlow } from './payment-flow';
import { SessionStore } from './session.store';
import { TransactionStore } from './transaction.store';

@Injectable({ providedIn: 'root' })
export class AuthenticationService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly session = inject(SessionStore);
  private readonly transactions = inject(TransactionStore);
  private readonly paymentFlow = inject(PaymentFlow);
  private readonly accounts = inject(AccountStore);

  private readonly _customer = signal<Customer | null>(null);
  readonly customer = this._customer.asReadonly();

  constructor() {
    this.session.onExpired = () => this.endExpiredSession();
  }

  login(request: LoginRequest): Observable<void> {
    return this.http
      .post<ApiResponse<string>>(`${environment.apiUrl}/customer-auth/login`, request)
      .pipe(map(({ result }) => this.startSession(result)));
  }

  register(request: RegistrationRequest): Observable<void> {
    return this.http
      .post<ApiResponse<RegistrationResult>>(
        `${environment.apiUrl}/customer/register-customer`,
        request,
      )
      .pipe(map(({ result }) => this.startSession(result?.token)));
  }

  loadCustomer(): Observable<Customer> {
    return this.http
      .get<ApiResponse<Customer>>(`${environment.apiUrl}/customer/${this.session.customerId()}`)
      .pipe(
        map(({ result }) => {
          if (!result) throw new AppError('server', SERVER_MESSAGE);
          return result;
        }),
        tap((customer) => this._customer.set(customer)),
      );
  }

  /** The backend has no logout API. The token is dropped here and runs out on its own. */
  logout(): void {
    this.transactions.forget();
    this.endSession();
    void this.router.navigate(['/login']);
  }

  /** Payment references are kept, so the same customer still sees them after signing in again. */
  endExpiredSession(): void {
    if (!this.session.isAuthenticated()) return;
    const returnUrl = this.router.url;
    this.endSession();
    void this.router.navigate(['/login'], { queryParams: { reason: 'expired', returnUrl } });
  }

  private startSession(token: string | null | undefined): void {
    if (!token || !this.session.start(token)) {
      throw new AppError('server', 'The bank did not return a valid session. Please try again.');
    }
    this.transactions.open();
  }

  private endSession(): void {
    this.session.clear();
    this.transactions.close();
    this.paymentFlow.reset();
    this.accounts.clear();
    this._customer.set(null);
  }
}
