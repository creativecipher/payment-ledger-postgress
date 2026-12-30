import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse, Page } from '../models/api.models';
import { AccountSummary } from '../models/dashboard.models';
import { LedgerEntry, LedgerQuery } from '../models/ledger.models';
import { requireResult, toParams } from './api-helpers';

/** The backend refuses an account that does not belong to the signed-in customer. */
@Injectable({ providedIn: 'root' })
export class LedgerService {
  private readonly http = inject(HttpClient);

  /** Newest entry first. */
  getEntries(accountId: number, query: LedgerQuery): Observable<Page<LedgerEntry>> {
    return this.http
      .get<ApiResponse<Page<LedgerEntry>>>(`${environment.apiUrl}/account/${accountId}/ledger`, {
        params: toParams(query),
      })
      .pipe(map(requireResult));
  }

  getSummary(accountId: number): Observable<AccountSummary> {
    return this.http
      .get<ApiResponse<AccountSummary>>(`${environment.apiUrl}/account/${accountId}/summary`)
      .pipe(map(requireResult));
  }
}
