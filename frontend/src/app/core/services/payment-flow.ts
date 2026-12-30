import { Injectable, inject, signal } from '@angular/core';
import { Observable, finalize } from 'rxjs';
import { toAppError } from '../errors/app-error';
import { PaymentDetails } from '../models/transaction.models';
import { AccountStore } from './account.store';
import { PaymentAttempt, PaymentOutcome, PaymentService } from './payment.service';
import { SessionStore } from './session.store';
import { TransactionStore } from './transaction.store';

/**
 * The payment in progress. It lives outside the page on purpose: if the customer leaves the page
 * while a payment is processing, the request keeps running and coming back shows the same payment
 * instead of an empty form.
 */
@Injectable({ providedIn: 'root' })
export class PaymentFlow {
  private readonly payments = inject(PaymentService);
  private readonly store = inject(TransactionStore);
  private readonly session = inject(SessionStore);
  private readonly accounts = inject(AccountStore);

  private readonly _attempt = signal<PaymentAttempt | null>(null);
  private readonly _outcome = signal<PaymentOutcome | null>(null);
  private readonly _busy = signal(false);

  readonly attempt = this._attempt.asReadonly();
  readonly outcome = this._outcome.asReadonly();
  readonly busy = this._busy.asReadonly();

  /** Sends a new payment. Does nothing while another one is open. */
  pay(details: PaymentDetails): void {
    if (this._busy() || this._attempt()) return;
    const attempt = { ...details, transCode: crypto.randomUUID() };
    this._attempt.set(attempt);
    this.store.remember(attempt.transCode);
    this.run(attempt, this.payments.submit(attempt));
  }

  /**
   * Sends the same payment again with the same reference, which the backend pays at most once.
   * Offered only when the backend has no record of it.
   */
  sendAgain(): void {
    const attempt = this._attempt();
    if (!attempt || this._busy() || this._outcome()?.kind !== 'notRecorded') return;
    this.run(attempt, this.payments.submit(attempt));
  }

  checkStatus(): void {
    const attempt = this._attempt();
    if (!attempt || this._busy()) return;
    this.run(attempt, this.payments.checkStatus(attempt));
  }

  reset(): void {
    this._attempt.set(null);
    this._outcome.set(null);
    this._busy.set(false);
  }

  private run(attempt: PaymentAttempt, request: Observable<PaymentOutcome>): void {
    this._busy.set(true);
    const customerId = this.session.customerId();
    const isCurrent = () => this._attempt() === attempt;
    request.pipe(finalize(() => isCurrent() && this._busy.set(false))).subscribe({
      next: (outcome) => {
        // The answer can arrive after someone else signed in on this tab.
        if (this.session.customerId() !== customerId) return;
        if ('transaction' in outcome && outcome.transaction) {
          this.store.save(outcome.transaction);
          this.accounts.load();
        }
        if (isCurrent()) this._outcome.set(outcome);
      },
      error: (error: unknown) => {
        if (isCurrent()) {
          this._outcome.set({
            kind: 'failed',
            reason: toAppError(error).message,
            transaction: null,
          });
        }
      },
    });
  }
}
