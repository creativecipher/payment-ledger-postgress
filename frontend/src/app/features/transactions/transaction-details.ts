import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Subscription, finalize } from 'rxjs';
import { AppError, toAppError } from '../../core/errors/app-error';
import { TransactionService } from '../../core/services/transaction.service';
import { TransactionStore, isSettled } from '../../core/services/transaction.store';
import { Transaction } from '../../core/models/transaction.models';
import { EmptyState } from '../../shared/components/empty-state';
import { Icon } from '../../shared/components/icon';
import { Loading } from '../../shared/components/loading';
import { MessageBox } from '../../shared/components/message-box';
import { PageHeader } from '../../shared/components/page-header';
import { StatusBadge } from '../../shared/components/status-badge';

@Component({
  selector: 'app-transaction-details',
  imports: [
    CurrencyPipe,
    DatePipe,
    EmptyState,
    Icon,
    Loading,
    MessageBox,
    PageHeader,
    RouterLink,
    StatusBadge,
  ],
  template: `
    <div class="stack page">
      <a routerLink="/transactions"><app-icon name="back" /> Transaction history</a>
      <app-page-header heading="Transaction details">
        <button type="button" class="btn btn-quiet" [disabled]="loading()" (click)="load()">
          <app-icon name="refresh" /> Refresh status
        </button>
      </app-page-header>

      @if (error(); as problem) {
        @if (problem.kind === 'notFound') {
          <section class="panel">
            <app-empty-state icon="search" title="Transaction not found">
              <span class="break"
                >The bank has no transaction with the reference {{ transCode() }}.</span
              >
            </app-empty-state>
          </section>
        } @else {
          <app-message-box tone="error">{{ problem.message }}</app-message-box>
        }
      }

      @if (transaction(); as details) {
        @if (waiting()) {
          <app-message-box tone="warning">
            The bank has not confirmed the result yet. This usually settles within a minute.
          </app-message-box>
        }
        <section class="panel panel__body">
          <dl class="details">
            <dt>Status</dt>
            <dd><app-status-badge [status]="details.transStatus" /></dd>
            <dt>Amount</dt>
            <dd class="num">
              <strong>{{ details.amount | currency }}</strong>
            </dd>
            <dt>Transaction ID</dt>
            <dd class="num">{{ details.trasId }}</dd>
            <dt>Transaction reference</dt>
            <dd class="break">{{ details.transCode }}</dd>
            <dt>Sender account</dt>
            <dd class="num">{{ details.fromAccount }}</dd>
            <dt>Receiver account</dt>
            <dd class="num">{{ details.toAccount }}</dd>
            <dt>Type</dt>
            <dd>Transfer</dd>
            <dt>Transaction date</dt>
            <dd class="num">{{ details.transCreatedAt | date: 'd MMM y, HH:mm:ss' }}</dd>
            <dt>Created date</dt>
            <dd class="num">{{ details.transCreatedAt | date: 'd MMM y, HH:mm:ss' }}</dd>
            <!-- API INTEGRATION PLACEHOLDERS: the backend stores none of these three yet. -->
            <dt>Last updated date</dt>
            <dd class="soft">Not recorded by the backend</dd>
            <dt>Description</dt>
            <dd class="soft">Not recorded by the backend</dd>
            @if (details.transStatus === 'FAILED') {
              <dt>Failure reason</dt>
              <dd class="soft">Not recorded by the backend</dd>
            }
          </dl>
        </section>
      } @else if (loading()) {
        <section class="panel"><app-loading label="Loading the transaction…" /></section>
      }
    </div>
  `,
  styles: `
    .page {
      max-width: 48rem;
    }
  `,
})
export class TransactionDetails {
  private readonly api = inject(TransactionService);
  private readonly store = inject(TransactionStore);

  /** From the address. */
  readonly transCode = input.required<string>();

  protected readonly transaction = signal<Transaction | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<AppError | null>(null);
  protected readonly waiting = computed(() => {
    const transaction = this.transaction();
    return transaction !== null && !isSettled(transaction);
  });

  constructor() {
    effect((onCleanup) => {
      this.transCode();
      untracked(() => {
        this.transaction.set(null);
        const request = this.load();
        onCleanup(() => request.unsubscribe());
      });
    });
  }

  protected load(): Subscription {
    this.loading.set(true);
    this.error.set(null);
    return this.api
      .getByReference(this.transCode())
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (transaction) => {
          this.transaction.set(transaction);
          this.store.update(transaction);
        },
        error: (error: unknown) => this.error.set(toAppError(error)),
      });
  }
}
