import { Injectable, inject, signal } from '@angular/core';
import { Subscription, finalize } from 'rxjs';
import { toAppError } from '../errors/app-error';
import { Account } from '../models/account.models';
import { AccountService } from './account.service';

/** The signed-in customer's accounts. Balances always come from the backend. */
@Injectable({ providedIn: 'root' })
export class AccountStore {
  private readonly api = inject(AccountService);
  private request?: Subscription;

  private readonly _accounts = signal<Account[] | null>(null);
  private readonly _loading = signal(false);
  private readonly _error = signal('');

  /** Null until the first answer, and after a failed one, so an old balance is never shown. */
  readonly accounts = this._accounts.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly error = this._error.asReadonly();

  load(): void {
    this.request?.unsubscribe();
    this._loading.set(true);
    this._error.set('');
    this.request = this.api
      .getMyAccounts()
      .pipe(finalize(() => this._loading.set(false)))
      .subscribe({
        next: (accounts) => this._accounts.set(accounts),
        error: (error: unknown) => {
          this._accounts.set(null);
          this._error.set(toAppError(error).message);
        },
      });
  }

  clear(): void {
    this.request?.unsubscribe();
    this._accounts.set(null);
    this._error.set('');
  }
}
