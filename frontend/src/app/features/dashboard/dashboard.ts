import { CurrencyPipe, DecimalPipe, TitleCasePipe, formatDate } from '@angular/common';
import { Component, LOCALE_ID, computed, effect, inject, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Page } from '../../core/models/api.models';
import { AccountSummary } from '../../core/models/dashboard.models';
import {
  DEFAULT_QUERY,
  HistoryTransaction,
  StatusCounts,
  TransactionStatus,
} from '../../core/models/transaction.models';
import { AccountStore } from '../../core/services/account.store';
import { LedgerService } from '../../core/services/ledger.service';
import { RemoteData } from '../../core/services/remote-data';
import { TransactionService } from '../../core/services/transaction.service';
import { BarChart, BarSeries } from '../../shared/components/bar-chart';
import { EmptyState } from '../../shared/components/empty-state';
import { Icon } from '../../shared/components/icon';
import { Loading } from '../../shared/components/loading';
import { MessageBox } from '../../shared/components/message-box';
import { PageHeader } from '../../shared/components/page-header';
import { TransactionTable } from '../../shared/components/transaction-table';
import { STATUS_VIEWS } from '../../shared/status-view';

const STATUS_ORDER: TransactionStatus[] = ['SUCCESS', 'SUSPENDED', 'INITIALED', 'FAILED'];

@Component({
  selector: 'app-dashboard',
  imports: [
    BarChart,
    CurrencyPipe,
    DecimalPipe,
    EmptyState,
    Icon,
    Loading,
    MessageBox,
    PageHeader,
    RouterLink,
    TitleCasePipe,
    TransactionTable,
  ],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class Dashboard {
  private readonly ledger = inject(LedgerService);
  private readonly transactions = inject(TransactionService);
  private readonly locale = inject(LOCALE_ID);
  protected readonly accounts = inject(AccountStore);

  private readonly selectedId = signal<number | null>(null);
  /** One account at a time: adding balances up is the bank's job, not this app's. */
  protected readonly account = computed(() => {
    const all = this.accounts.accounts() ?? [];
    return all.find(({ accountId }) => accountId === this.selectedId()) ?? all[0] ?? null;
  });
  private readonly accountId = computed(() => this.account()?.accountId ?? null);

  protected readonly summary = new RemoteData<AccountSummary>();
  protected readonly history = new RemoteData<Page<HistoryTransaction>>();
  protected readonly statusCounts = new RemoteData<StatusCounts>();

  protected readonly monthlyChart = computed(() => {
    const monthly = this.summary.data()?.monthly;
    if (!monthly) return null;
    const series: BarSeries[] = [
      { label: 'Credits', values: monthly.map(({ credits }) => credits), color: '#257de0' },
      { label: 'Debits', values: monthly.map(({ debits }) => debits), color: '#f47230' },
    ];
    const labels = monthly.map(({ month }) => formatDate(`${month}-01`, 'MMM y', this.locale));
    return { labels, series };
  });

  protected readonly statusChart = computed(() => {
    const counts = this.statusCounts.data();
    if (!counts || STATUS_ORDER.every((status) => !counts[status])) return null;
    const series: BarSeries[] = [
      {
        label: 'Transactions',
        values: STATUS_ORDER.map((status) => counts[status]),
        color: STATUS_ORDER.map((status) => STATUS_VIEWS[status].chartColor),
      },
    ];
    return { labels: STATUS_ORDER.map((status) => STATUS_VIEWS[status].label), series };
  });

  constructor() {
    this.accounts.load();
    this.loadTransactions();
    effect(() => {
      this.accountId();
      untracked(() => {
        // Never leave one account's totals next to another account's balance.
        this.summary.clear();
        this.loadSummary();
      });
    });
  }

  protected selectAccount(id: string): void {
    this.selectedId.set(Number(id));
  }

  protected load(): void {
    this.loadSummary();
    this.loadTransactions();
  }

  private loadSummary(): void {
    const accountId = this.accountId();
    if (accountId !== null) this.summary.load(this.ledger.getSummary(accountId));
  }

  private loadTransactions(): void {
    this.history.load(this.transactions.getHistory({ ...DEFAULT_QUERY, size: 5 }));
    this.statusCounts.load(this.transactions.getStatusCounts());
  }
}
