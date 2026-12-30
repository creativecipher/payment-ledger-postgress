import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Account } from '../models/account.models';
import { ApiResponse } from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class AccountService {
  private readonly http = inject(HttpClient);

  /** The backend takes the customer from the token, so there is nothing to pass. */
  getMyAccounts(): Observable<Account[]> {
    return this.http
      .get<ApiResponse<Account[]>>(`${environment.apiUrl}/account/my-accounts`)
      .pipe(map(({ result }) => result ?? []));
  }
}
