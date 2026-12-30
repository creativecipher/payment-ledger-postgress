import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { finalize } from 'rxjs';
import { toAppError } from '../../core/errors/app-error';
import { AuthenticationService } from '../../core/services/authentication.service';
import { SessionStore } from '../../core/services/session.store';
import { Loading } from '../../shared/components/loading';
import { MessageBox } from '../../shared/components/message-box';
import { PageHeader } from '../../shared/components/page-header';

@Component({
  selector: 'app-profile',
  imports: [DatePipe, Loading, MessageBox, PageHeader],
  template: `
    <div class="stack">
      <app-page-header heading="Profile" />
      @if (error(); as text) {
        <app-message-box tone="error">
          {{ text }}
          <button type="button" class="btn btn-sm btn-quiet" (click)="load()">Try again</button>
        </app-message-box>
      }
      @if (customer(); as details) {
        <section class="panel panel__body">
          <dl class="details">
            <dt>Name</dt>
            <dd class="break">{{ details.firstName }} {{ details.lastName }}</dd>
            <dt>Email</dt>
            <dd class="break">{{ details.emailId }}</dd>
            <dt>Phone number</dt>
            <dd class="num">{{ details.phoneNo }}</dd>
            <dt>Customer ID</dt>
            <dd class="num">{{ details.customerId }}</dd>
            <dt>Signed in until</dt>
            <dd class="num">{{ expiresAt() | date: 'd MMM y, HH:mm' }}</dd>
          </dl>
        </section>
      } @else if (loading()) {
        <section class="panel"><app-loading label="Loading your profile…" /></section>
      }
    </div>
  `,
})
export class Profile {
  private readonly auth = inject(AuthenticationService);
  protected readonly expiresAt = inject(SessionStore).expiresAt;
  protected readonly customer = this.auth.customer;
  protected readonly loading = signal(false);
  protected readonly error = signal('');

  constructor() {
    // The main layout has normally loaded it already.
    if (!this.customer()) this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set('');
    this.auth
      .loadCustomer()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({ error: (error: unknown) => this.error.set(toAppError(error).message) });
  }
}
