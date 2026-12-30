import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { debounceTime } from 'rxjs';
import { Page } from '../../core/models/api.models';
import {
  DEFAULT_QUERY,
  HistoryTransaction,
  TransactionQuery,
  TransactionSortKey,
} from '../../core/models/transaction.models';
import { RemoteData } from '../../core/services/remote-data';
import { TransactionService } from '../../core/services/transaction.service';
import { EmptyState } from '../../shared/components/empty-state';
import { Loading } from '../../shared/components/loading';
import { MessageBox } from '../../shared/components/message-box';
import { PageHeader } from '../../shared/components/page-header';
import { Pager } from '../../shared/components/pager';
import { TransactionTable } from '../../shared/components/transaction-table';

@Component({
  selector: 'app-transaction-history',
  imports: [
    EmptyState,
    Loading,
    MessageBox,
    PageHeader,
    Pager,
    ReactiveFormsModule,
    RouterLink,
    TransactionTable,
  ],
  templateUrl: './transaction-history.html',
})
export class TransactionHistory {
  private readonly api = inject(TransactionService);
  private readonly builder = inject(NonNullableFormBuilder);

  readonly filters = this.builder.group({
    search: '',
    fromDate: '',
    toDate: '',
    status: this.builder.control<TransactionQuery['status']>(''),
    direction: this.builder.control<TransactionQuery['direction']>(''),
    minAmount: this.builder.control<number | null>(null),
    maxAmount: this.builder.control<number | null>(null),
  });

  protected readonly query = signal(DEFAULT_QUERY);
  protected readonly history = new RemoteData<Page<HistoryTransaction>>();

  constructor() {
    this.load({});
    this.filters.valueChanges
      // One call after the customer stops typing, not one for each key.
      .pipe(debounceTime(300), takeUntilDestroyed())
      .subscribe(() => this.load({ ...this.filters.getRawValue(), page: 1 }));
  }

  /** Asks the backend again with these changes. */
  protected load(changes: Partial<TransactionQuery>): void {
    this.query.update((query) => ({ ...query, ...changes }));
    this.history.load(this.api.getHistory(this.query()));
  }

  protected sort(sortBy: TransactionSortKey): void {
    const { sortBy: current, sortDirection } = this.query();
    const reverse = current === sortBy && sortDirection === 'DESC';
    this.load({ sortBy, sortDirection: reverse ? 'ASC' : 'DESC', page: 1 });
  }

  protected hasFilters(): boolean {
    return Object.values(this.filters.getRawValue()).some(
      (value) => value !== '' && value !== null,
    );
  }
}
