import { Component, computed, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { toAppError } from '../../core/errors/app-error';
import { AuthenticationService } from '../../core/services/authentication.service';
import { FieldError } from '../../shared/components/field-error';
import { MessageBox } from '../../shared/components/message-box';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink, FieldError, MessageBox],
  template: `
    <h1>Sign in</h1>
    @if (reason() === 'expired' && !error()) {
      <app-message-box tone="warning"
        >Your session has ended. Sign in again to continue.</app-message-box
      >
    }
    @if (error(); as text) {
      <app-message-box tone="error">{{ text }}</app-message-box>
    }

    <form class="stack" [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <div>
        <label class="form-label" for="email">Email</label>
        <input
          id="email"
          type="email"
          class="form-control"
          formControlName="emailId"
          autocomplete="username"
        />
        <app-field-error [control]="form.controls.emailId" [messages]="emailMessages" />
      </div>
      <div>
        <label class="form-label" for="password">Password</label>
        <input
          id="password"
          type="password"
          class="form-control"
          formControlName="password"
          autocomplete="current-password"
        />
        <app-field-error [control]="form.controls.password" [messages]="passwordMessages" />
      </div>
      <button type="submit" class="btn btn-primary" [disabled]="busy()">
        @if (busy()) {
          <span class="spinner-border spinner-border-sm" aria-hidden="true"></span> Signing in…
        } @else {
          Sign in
        }
      </button>
    </form>
    <p class="soft">New here? <a routerLink="/register">Create a profile</a></p>
  `,
  styleUrl: './auth.scss',
})
export class Login {
  private readonly auth = inject(AuthenticationService);
  private readonly router = inject(Router);

  /** Query parameters set by the auth guard and by an ended session. */
  readonly reason = input<string>();
  readonly returnUrl = input<string>();

  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly emailMessages = {
    required: 'Enter your email.',
    email: 'Enter a valid email, such as name@example.com.',
  };
  protected readonly passwordMessages = {
    required: 'Enter your password.',
    pattern: 'Enter your password.',
  };

  readonly form = inject(NonNullableFormBuilder).group({
    emailId: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.pattern(/\S/)]],
  });

  /** Only paths inside this app, so a crafted link cannot send people to another site. */
  private readonly target = computed(() => {
    const url = this.returnUrl() ?? '';
    return /^\/(?![/\\])/.test(url) ? url : '/dashboard';
  });

  submit(): void {
    if (this.busy()) return;
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.busy.set(true);
    this.error.set('');
    this.auth
      .login(this.form.getRawValue())
      .pipe(finalize(() => this.busy.set(false)))
      .subscribe({
        next: () => void this.router.navigateByUrl(this.target()),
        error: (error: unknown) => {
          const { kind, message } = toAppError(error);
          // The backend answers 400 for an unknown email and 401 for a wrong password.
          const refused = kind === 'unauthorized' || kind === 'validation';
          this.error.set(refused ? 'The email or password is not correct.' : message);
        },
      });
  }
}
