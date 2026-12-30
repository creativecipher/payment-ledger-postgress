import { TitleCasePipe } from '@angular/common';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { debounceTime } from 'rxjs';
import { Page } from '../../core/models/api.models';
import { LedgerEntry, LedgerQuery } from '../../core/models/ledger.models';
import { AccountStore } from '../../core/services/account.store';
import { LedgerService } from '../../core/services/ledger.service';
import { RemoteData } from '../../core/services/remote-data';
import { EmptyState } from '../../shared/components/empty-state';
import { Loading } from '../../shared/components/loading';
import { MessageBox } from '../../shared/components/message-box';
import { PageHeader } from '../../shared/components/page-header';
import { Pager } from '../../shared/components/pager';
import { LedgerTable } from './ledger-table';

@Component({
  selector: 'app-ledger',
  imports: [
    EmptyState,
    LedgerTable,
    Loading,
    MessageBox,
    PageHeader,
    Pager,
    ReactiveFormsModule,
    TitleCasePipe,
  ],
  templateUrl: './ledger.html',
})
export class Ledger {
  private readonly api = inject(LedgerService);
  private readonly builder = inject(NonNullableFormBuilder);
  protected readonly accounts = inject(AccountStore);

  private readonly chosenId = signal<number | null>(null);
  protected readonly accountId = computed(
    () => this.chosenId() ?? this.accounts.accounts()?.[0]?.accountId ?? null,
  );

  readonly filters = this.builder.group({
    entryType: this.builder.control<LedgerQuery['entryType']>(''),
    fromDate: '',
    toDate: '',
  });
  protected readonly query = signal<LedgerQuery>({
    ...this.filters.getRawValue(),
    page: 1,
    size: 10,
  });
  protected readonly entries = new RemoteData<Page<LedgerEntry>>();

  constructor() {
    this.accounts.load();
    effect(() => {
      this.accountId();
      untracked(() => {
        // Never leave one account's entries under another account's name.
        this.entries.clear();
        this.load({ page: 1 });
      });
    });
    this.filters.valueChanges
      .pipe(debounceTime(300), takeUntilDestroyed())
      .subscribe(() => this.load({ ...this.filters.getRawValue(), page: 1 }));
  }

  protected selectAccount(id: string): void {
    this.chosenId.set(Number(id));
  }

  protected load(changes: Partial<LedgerQuery>): void {
    this.query.update((query) => ({ ...query, ...changes }));
    const accountId = this.accountId();
    if (accountId !== null) this.entries.load(this.api.getEntries(accountId, this.query()));
  }

  protected hasFilters(): boolean {
    return Object.values(this.filters.getRawValue()).some((value) => value !== '');
  }
}
