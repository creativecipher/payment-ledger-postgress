import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AppError } from '../errors/app-error';
import { ApiResponse, Page } from '../models/api.models';
import {
  HistoryTransaction,
  StatusCounts,
  Transaction,
  TransactionQuery,
} from '../models/transaction.models';
import { requireResult, toParams } from './api-helpers';

@Injectable({ providedIn: 'root' })
export class TransactionService {
  private readonly http = inject(HttpClient);

  /** Fails with a "notFound" AppError when the backend has no such transaction. */
  getByReference(transCode: string): Observable<Transaction> {
    return this.http
      .get<ApiResponse<Transaction>>(
        `${environment.apiUrl}/trans/transCode/${encodeURIComponent(transCode)}`,
      )
      .pipe(
        map(({ result }) => {
          if (!result) throw new AppError('notFound', 'Transaction not found.', 404);
          return result;
        }),
      );
  }

  /** The backend filters, sorts and pages, and takes the customer from the token. */
  getHistory(query: TransactionQuery): Observable<Page<HistoryTransaction>> {
    return this.http
      .get<ApiResponse<Page<HistoryTransaction>>>(`${environment.apiUrl}/trans/my-transactions`, {
        params: toParams(query),
      })
      .pipe(map(requireResult));
  }

  /** Counts the same transactions that the history lists. */
  getStatusCounts(): Observable<StatusCounts> {
    return this.http
      .get<ApiResponse<StatusCounts>>(`${environment.apiUrl}/trans/my-status-counts`)
      .pipe(map(requireResult));
  }
}
