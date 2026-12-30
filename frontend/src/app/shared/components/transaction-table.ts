import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { HistoryTransaction, TransactionSortKey } from '../../core/models/transaction.models';
import { StatusBadge } from './status-badge';

@Component({
  selector: 'app-transaction-table',
  imports: [CurrencyPipe, DatePipe, RouterLink, StatusBadge],
  template: `
    <div class="table-box">
      <table class="data-table">
        <thead>
          <tr>
            @for (column of columns; track column.label) {
              <th
                scope="col"
                [class.end]="column.key === 'amount'"
                [attr.aria-sort]="sortable() ? ariaSort(column.key) : null"
              >
                @if (sortable() && column.key; as key) {
                  <button type="button" (click)="sort.emit(key)">
                    {{ column.label }}
                    <span aria-hidden="true">{{ arrow(key) }}</span>
                  </button>
                } @else {
                  {{ column.label }}
                }
              </th>
            }
            <th scope="col">{{ lastColumn() === 'type' ? 'Type' : 'Description' }}</th>
            <th scope="col"><span class="visually-hidden">Action</span></th>
          </tr>
        </thead>
        <tbody>
          @for (row of rows(); track row.transCode) {
            <tr>
              <td data-label="Transaction ID" class="num">{{ row.trasId }}</td>
              <td data-label="Date" class="num">
                {{ row.transCreatedAt | date: 'd MMM y, HH:mm' }}
              </td>
              <td data-label="Sender" class="num">{{ row.fromAccount }}</td>
              <td data-label="Receiver" class="num">{{ row.toAccount }}</td>
              <td data-label="Amount" class="num end">
                <span
                  >{{ row.amount | currency }}
                  @switch (row.direction) {
                    @case ('DEBIT') {
                      <span class="debit side">Debit</span>
                    }
                    @case ('CREDIT') {
                      <span class="credit side">Credit</span>
                    }
                    @case ('INTERNAL') {
                      <span class="soft side">Own accounts</span>
                    }
                  }
                </span>
              </td>
              <td data-label="Status">
                <app-status-badge [status]="row.transStatus" />
              </td>
              @if (lastColumn() === 'type') {
                <td data-label="Type">Transfer</td>
              } @else {
                <td data-label="Description" class="soft">Not recorded</td>
              }
              <td>
                <a [routerLink]="['/transactions', row.transCode]">
                  View details<span class="visually-hidden"> of transaction {{ row.trasId }}</span>
                </a>
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
  styles: `
    button {
      padding: 0;
      border: 0;
      background: none;
      color: inherit;
      font: inherit;
      &:hover {
        color: var(--ink);
      }
    }
    .side {
      margin-left: 0.4rem;
      font-size: 0.8125rem;
    }
    a {
      white-space: nowrap;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TransactionTable {
  readonly rows = input.required<HistoryTransaction[]>();
  readonly lastColumn = input<'type' | 'description'>('type');
  readonly sortable = input(false);
  readonly sortBy = input<TransactionSortKey>('transCreatedAt');
  readonly sortDirection = input<'ASC' | 'DESC'>('DESC');
  readonly sort = output<TransactionSortKey>();

  protected readonly columns: { label: string; key?: TransactionSortKey }[] = [
    { label: 'Transaction ID', key: 'trasId' },
    { label: 'Date', key: 'transCreatedAt' },
    { label: 'Sender' },
    { label: 'Receiver' },
    { label: 'Amount', key: 'amount' },
    { label: 'Status', key: 'transStatus' },
  ];

  protected ariaSort(key?: TransactionSortKey): string | null {
    if (!key) return null;
    if (key !== this.sortBy()) return 'none';
    return this.sortDirection() === 'ASC' ? 'ascending' : 'descending';
  }

  protected arrow(key: TransactionSortKey): string {
    if (key !== this.sortBy()) return '↕';
    return this.sortDirection() === 'ASC' ? '↑' : '↓';
  }
}
