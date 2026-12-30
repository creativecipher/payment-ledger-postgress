import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LedgerEntry } from '../../core/models/ledger.models';

/** Shows ledger lines exactly as the backend recorded them. Nothing is added up here. */
@Component({
  selector: 'app-ledger-table',
  imports: [CurrencyPipe, DatePipe, RouterLink],
  template: `
    <table class="data-table">
      <thead>
        <tr>
          <th scope="col">Date</th>
          <th scope="col">Reference</th>
          <th scope="col">Description</th>
          <th scope="col" class="end">Debit</th>
          <th scope="col" class="end">Credit</th>
          <th scope="col" class="end">Running balance</th>
        </tr>
      </thead>
      <tbody>
        @for (entry of entries(); track entry.auditLog) {
          <tr>
            <td data-label="Date" class="num">
              {{ entry.ledgerAuditCreatedAt | date: 'd MMM y, HH:mm' }}
            </td>
            <td data-label="Reference" class="break">
              <a [routerLink]="['/transactions', entry.transCode]">{{ entry.transCode }}</a>
            </td>
            <td data-label="Description">
              {{ entry.entryType === 'DEBIT' ? 'Money out' : 'Money in' }}
            </td>
            <td
              data-label="Debit"
              class="num end debit"
              [class.blank]="entry.entryType === 'CREDIT'"
            >
              {{ entry.entryType === 'DEBIT' ? (entry.amount | currency) : '' }}
            </td>
            <td
              data-label="Credit"
              class="num end credit"
              [class.blank]="entry.entryType === 'DEBIT'"
            >
              {{ entry.entryType === 'CREDIT' ? (entry.amount | currency) : '' }}
            </td>
            <td data-label="Running balance" class="num end">
              {{ entry.balanceAfter | currency }}
            </td>
          </tr>
        }
      </tbody>
    </table>
  `,
  host: { class: 'table-box' },
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LedgerTable {
  readonly entries = input.required<LedgerEntry[]>();
}
