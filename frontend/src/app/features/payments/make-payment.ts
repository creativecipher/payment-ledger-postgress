import { CurrencyPipe, DatePipe, TitleCasePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { environment } from '../../../environments/environment';
import { PaymentDetails } from '../../core/models/transaction.models';
import { AccountStore } from '../../core/services/account.store';
import { PaymentFlow } from '../../core/services/payment-flow';
import { TransactionStore } from '../../core/services/transaction.store';
import { ConfirmDialog } from '../../shared/components/confirm-dialog';
import { FieldError } from '../../shared/components/field-error';
import { Icon } from '../../shared/components/icon';
import { Loading } from '../../shared/components/loading';
import { MessageBox } from '../../shared/components/message-box';
import { PageHeader } from '../../shared/components/page-header';
import {
  accountNumber,
  differentAccounts,
  paymentAmount,
} from '../../shared/validators/payment.validators';

@Component({
  selector: 'app-make-payment',
  imports: [
    ConfirmDialog,
    CurrencyPipe,
    DatePipe,
    FieldError,
    Icon,
    Loading,
    MessageBox,
    PageHeader,
    ReactiveFormsModule,
    RouterLink,
    TitleCasePipe,
  ],
  templateUrl: './make-payment.html',
  styleUrl: './make-payment.scss',
})
export class MakePayment {
  protected readonly flow = inject(PaymentFlow);
  private readonly store = inject(TransactionStore);
  protected readonly accounts = inject(AccountStore);

  protected readonly currency = environment.currency;
  protected readonly accountMessages = {
    from: { required: 'Choose the sender account.' },
    to: {
      required: 'Enter the receiver account.',
      accountNumber: 'An account number has digits only.',
    },
  };
  protected readonly amountMessages = {
    required: 'Enter an amount.',
    notNumeric: 'Enter the amount as a number, such as 250.50.',
    notPositive: 'The amount must be greater than zero.',
    tooManyDecimals: 'Use at most 2 decimal places.',
    tooLarge: 'This amount is too large.',
  };

  readonly form = inject(NonNullableFormBuilder).group(
    {
      fromAccount: ['', Validators.required],
      toAccount: ['', [Validators.required, accountNumber]],
      amount: ['', [Validators.required, paymentAmount]],
      // API INTEGRATION PLACEHOLDER: the backend has no field for a description, so none is sent.
      description: [{ value: '', disabled: true }],
    },
    { validators: differentAccounts },
  );

  /** The details waiting for the customer's confirmation. */
  protected readonly review = signal<PaymentDetails | null>(null);
  protected readonly similar = computed(() => {
    const details = this.review();
    return details && this.store.findSimilar(details);
  });

  constructor() {
    this.accounts.load();
  }

  protected sameAccount(): boolean {
    return this.form.hasError('sameAccount') && this.form.controls.toAccount.touched;
  }

  submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.flow.attempt()) return;
    const { fromAccount, toAccount, amount } = this.form.getRawValue();
    this.review.set({
      fromAccount: Number(fromAccount),
      toAccount: Number(toAccount),
      amount: Number(amount),
    });
  }

  confirm(): void {
    const details = this.review();
    this.review.set(null);
    if (details) this.flow.pay(details);
  }

  /** Keeps the details, so the customer can correct them. The next payment gets a new reference. */
  protected edit(): void {
    const attempt = this.flow.attempt();
    if (attempt) {
      this.form.patchValue({
        fromAccount: String(attempt.fromAccount),
        toAccount: String(attempt.toAccount),
        amount: String(attempt.amount),
      });
    }
    this.flow.reset();
  }

  protected startNew(): void {
    this.form.reset();
    this.flow.reset();
  }
}
