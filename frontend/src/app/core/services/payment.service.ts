import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, of, switchMap, throwError, timeout } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AppError, toAppError } from '../errors/app-error';
import { ApiResponse } from '../models/api.models';
import {
  CreateTransactionRequest,
  PaymentDetails,
  Transaction,
} from '../models/transaction.models';
import { TransactionService } from './transaction.service';

/** One payment the customer confirmed. The reference never changes, whatever happens to it. */
export interface PaymentAttempt extends PaymentDetails {
  transCode: string;
}

export type PaymentOutcome =
  /** The backend says SUCCESS. */
  | { kind: 'success'; transaction: Transaction }
  /** The backend refused the payment or says FAILED. */
  | { kind: 'failed'; reason: string; transaction: Transaction | null }
  /** The backend has the payment but does not know its result yet. */
  | { kind: 'pending'; transaction: Transaction }
  /** The backend has no payment with this reference. */
  | { kind: 'notRecorded' }
  /** The reference belongs to a payment with other details. */
  | { kind: 'mismatch'; transaction: Transaction }
  /** The result could not be read. The payment may or may not have gone through. */
  | { kind: 'unknown'; reason: string };

/** The backend gives up on its own calls after 5 seconds each, so this is only a last resort. */
const PAYMENT_TIMEOUT_MS = 30_000;

/**
 * Sends payments. Rules:
 * - Only the transaction status decides the outcome, never the HTTP code on its own.
 * - A payment is never sent again automatically. When the answer is unclear, the status is read
 *   with a GET instead.
 */
@Injectable({ providedIn: 'root' })
export class PaymentService {
  private readonly http = inject(HttpClient);
  private readonly transactions = inject(TransactionService);

  submit(attempt: PaymentAttempt): Observable<PaymentOutcome> {
    const request: CreateTransactionRequest = {
      transCode: attempt.transCode,
      fromAccount: attempt.fromAccount,
      toAccount: attempt.toAccount,
      amount: attempt.amount,
      transType: 'TRANSFER',
    };
    return this.http
      .post<ApiResponse<Transaction>>(`${environment.apiUrl}/trans/create-transaction`, request)
      .pipe(
        timeout(PAYMENT_TIMEOUT_MS),
        // A 202 can carry an error body with no transaction in it.
        switchMap((body) =>
          isTransaction(body?.result)
            ? of(this.classify(body.result, attempt))
            : this.checkStatus(attempt),
        ),
        catchError((error: unknown) => this.handleError(toAppError(error), attempt)),
      );
  }

  checkStatus(attempt: PaymentAttempt): Observable<PaymentOutcome> {
    return this.transactions.getByReference(attempt.transCode).pipe(
      map((transaction) => this.classify(transaction, attempt)),
      catchError((error: unknown) => {
        const { kind, message } = toAppError(error);
        return of<PaymentOutcome>(
          kind === 'notFound' ? { kind: 'notRecorded' } : { kind: 'unknown', reason: message },
        );
      }),
    );
  }

  private handleError(error: AppError, attempt: PaymentAttempt): Observable<PaymentOutcome> {
    // The gateway stopped the request, so no payment was made. The interceptor handles sign-in.
    if (error.kind === 'unauthorized' || error.kind === 'forbidden') return throwError(() => error);

    // Some failures still include the transaction, for example a repeated reference.
    const result = (error.body as ApiResponse<unknown> | null)?.result;
    if (isTransaction(result)) return of(this.classify(result, attempt));

    const refused = error.status >= 400 && error.status < 500 && error.kind !== 'duplicate';
    return this.checkStatus(attempt).pipe(
      map((outcome): PaymentOutcome => {
        if (!refused) return outcome;
        if (outcome.kind === 'failed') return { ...outcome, reason: error.message };
        // Refused before a transaction was created, or its record could not be read.
        if (outcome.kind === 'notRecorded' || outcome.kind === 'unknown') {
          return { kind: 'failed', reason: error.message, transaction: null };
        }
        return outcome;
      }),
    );
  }

  private classify(transaction: Transaction, attempt: PaymentAttempt): PaymentOutcome {
    // Reading the status of a reused reference returns the first payment, with other details.
    const sameDetails =
      transaction.fromAccount === attempt.fromAccount &&
      transaction.toAccount === attempt.toAccount &&
      transaction.amount === attempt.amount;
    if (!sameDetails) return { kind: 'mismatch', transaction };

    switch (transaction.transStatus) {
      case 'SUCCESS':
        return { kind: 'success', transaction };
      case 'FAILED':
        return { kind: 'failed', reason: 'The bank marked this payment as failed.', transaction };
      default:
        return { kind: 'pending', transaction };
    }
  }
}

function isTransaction(value: unknown): value is Transaction {
  const candidate = value as Partial<Transaction> | null | undefined;
  return typeof candidate?.transCode === 'string' && typeof candidate.transStatus === 'string';
}
