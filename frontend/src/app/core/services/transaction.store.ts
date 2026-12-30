import { Injectable, computed, inject, signal } from '@angular/core';
import { EMPTY, catchError, from, mergeMap } from 'rxjs';
import { AppError } from '../errors/app-error';
import { PaymentDetails, Transaction } from '../models/transaction.models';
import { SessionStore } from './session.store';
import { TransactionService } from './transaction.service';

interface SavedReference {
  transCode: string;
}

/**
 * The payments sent from this tab, for the "waiting" notifications and the duplicate warning.
 *
 * Only references are saved in sessionStorage. Amounts, accounts and statuses are always read
 * again from the backend, which stays the source of truth.
 */
@Injectable({ providedIn: 'root' })
export class TransactionStore {
  private readonly api = inject(TransactionService);
  private readonly session = inject(SessionStore);

  private readonly references = signal<SavedReference[]>([]);
  private readonly loaded = signal<ReadonlyMap<string, Transaction>>(new Map());

  /** Newest first. */
  readonly transactions = computed<Transaction[]>(() =>
    this.references()
      .flatMap(({ transCode }) => this.loaded().get(transCode) ?? [])
      .sort((a, b) => b.transCreatedAt.localeCompare(a.transCreatedAt)),
  );

  /** Payments whose result the bank has not confirmed yet. */
  readonly unsettled = computed(() =>
    this.transactions().filter((transaction) => !isSettled(transaction)),
  );

  constructor() {
    this.open();
  }

  /** Loads the signed-in customer's saved references. */
  open(): void {
    this.close();
    const key = this.storageKey();
    if (!key) return;
    this.references.set(readReferences(key));
    this.fetch(this.references().map(({ transCode }) => transCode));
  }

  /** Empties the screen but keeps the saved references. */
  close(): void {
    this.references.set([]);
    this.loaded.set(new Map());
  }

  /** Empties the screen and deletes the saved references. */
  forget(): void {
    const key = this.storageKey();
    if (key) sessionStorage.removeItem(key);
    this.close();
  }

  /** Called before a payment is sent, so its reference is not lost if the page closes. */
  remember(transCode: string): void {
    if (this.references().some((saved) => saved.transCode === transCode)) return;
    this.references.update((all) => [...all, { transCode }]);
    const key = this.storageKey();
    if (key) sessionStorage.setItem(key, JSON.stringify(this.references()));
  }

  save(transaction: Transaction): void {
    this.remember(transaction.transCode);
    this.put(transaction);
  }

  /** Takes over a newer status. Does nothing for a payment that was not sent from this tab. */
  update(transaction: Transaction): void {
    if (this.loaded().has(transaction.transCode)) this.put(transaction);
  }

  refreshUnsettled(): void {
    this.fetch(this.unsettled().map(({ transCode }) => transCode));
  }

  /** A payment with the same accounts and amount that went through or may still do so. */
  findSimilar(details: PaymentDetails): Transaction | null {
    const match = this.transactions().find(
      (transaction) =>
        transaction.transStatus !== 'FAILED' &&
        transaction.fromAccount === details.fromAccount &&
        transaction.toAccount === details.toAccount &&
        transaction.amount === details.amount,
    );
    return match ?? null;
  }

  private fetch(transCodes: string[]): void {
    const customerId = this.session.customerId();
    from(transCodes)
      .pipe(
        mergeMap(
          // One reference that cannot be read must not hide the others.
          (code) => this.api.getByReference(code).pipe(catchError((_: AppError) => EMPTY)),
          4,
        ),
      )
      .subscribe((transaction) => {
        if (this.session.customerId() === customerId) this.put(transaction);
      });
  }

  private put(transaction: Transaction): void {
    this.loaded.update((all) => new Map(all).set(transaction.transCode, transaction));
  }

  private storageKey(): string | null {
    const customerId = this.session.customerId();
    return customerId === null ? null : `payment-ledger.references.${customerId}`;
  }
}

export function isSettled({ transStatus }: Transaction): boolean {
  return transStatus === 'SUCCESS' || transStatus === 'FAILED';
}

function readReferences(key: string): SavedReference[] {
  try {
    const saved: unknown = JSON.parse(sessionStorage.getItem(key) ?? '[]');
    return Array.isArray(saved) ? saved.filter((item) => typeof item?.transCode === 'string') : [];
  } catch {
    return [];
  }
}
