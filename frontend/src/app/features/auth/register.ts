import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { toAppError } from '../../core/errors/app-error';
import { AuthenticationService } from '../../core/services/authentication.service';
import { FieldError } from '../../shared/components/field-error';
import { MessageBox } from '../../shared/components/message-box';

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink, FieldError, MessageBox],
  template: `
    <h1>Create a profile</h1>
    @if (error(); as text) {
      <app-message-box tone="error">{{ text }}</app-message-box>
    }

    <form class="stack" [formGroup]="form" (ngSubmit)="submit()" novalidate>
      <div class="pair">
        <div>
          <label class="form-label" for="first-name">First name</label>
          <input
            id="first-name"
            class="form-control"
            formControlName="firstName"
            autocomplete="given-name"
          />
          <app-field-error [control]="form.controls.firstName" [messages]="messages.firstName" />
        </div>
        <div>
          <label class="form-label" for="last-name">Last name</label>
          <input
            id="last-name"
            class="form-control"
            formControlName="lastName"
            autocomplete="family-name"
          />
          <app-field-error [control]="form.controls.lastName" [messages]="messages.lastName" />
        </div>
      </div>
      <div>
        <label class="form-label" for="phone">Phone number</label>
        <input
          id="phone"
          type="tel"
          class="form-control"
          formControlName="phoneNo"
          autocomplete="tel-national"
        />
        <app-field-error [control]="form.controls.phoneNo" [messages]="messages.phoneNo" />
      </div>
      <div>
        <label class="form-label" for="email">Email</label>
        <input
          id="email"
          type="email"
          class="form-control"
          formControlName="emailId"
          autocomplete="username"
        />
        <app-field-error [control]="form.controls.emailId" [messages]="messages.emailId" />
      </div>
      <div>
        <label class="form-label" for="password">Password</label>
        <input
          id="password"
          type="password"
          class="form-control"
          formControlName="password"
          autocomplete="new-password"
        />
        <app-field-error [control]="form.controls.password" [messages]="messages.password" />
      </div>
      <button type="submit" class="btn btn-primary" [disabled]="busy()">
        @if (busy()) {
          <span class="spinner-border spinner-border-sm" aria-hidden="true"></span> Creating
          profile…
        } @else {
          Create profile
        }
      </button>
    </form>
    <p class="soft">Already registered? <a routerLink="/login">Sign in</a></p>
  `,
  styleUrl: './auth.scss',
})
export class Register {
  private readonly auth = inject(AuthenticationService);
  private readonly router = inject(Router);

  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly messages = {
    firstName: { required: 'Enter your first name.' },
    lastName: { required: 'Enter your last name.' },
    phoneNo: {
      required: 'Enter your phone number.',
      pattern: 'Use 7 to 15 digits, with no spaces and no leading zero.',
    },
    emailId: {
      required: 'Enter your email.',
      email: 'Enter a valid email, such as name@example.com.',
    },
    password: {
      required: 'Choose a password.',
      minlength: 'Use at least 8 characters.',
      maxlength: 'Use at most 72 characters.',
    },
  };

  readonly form = inject(NonNullableFormBuilder).group({
    firstName: ['', Validators.required],
    lastName: ['', Validators.required],
    // The backend stores the phone as a number, which would drop a leading zero.
    phoneNo: ['', [Validators.required, Validators.pattern(/^[1-9]\d{6,14}$/)]],
    emailId: ['', [Validators.required, Validators.email]],
    // The backend hashes with BCrypt, which reads at most 72 bytes.
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
  });

  submit(): void {
    if (this.busy()) return;
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    this.busy.set(true);
    this.error.set('');
    const value = this.form.getRawValue();
    this.auth
      .register({ ...value, phoneNo: Number(value.phoneNo) })
      .pipe(finalize(() => this.busy.set(false)))
      .subscribe({
        next: () => void this.router.navigateByUrl('/dashboard'),
        error: (error: unknown) => {
          const { kind, message } = toAppError(error);
          // The backend answers a taken email or phone with a plain 500, so the cause is not certain.
          this.error.set(
            kind === 'server'
              ? 'We could not create your profile. If this email or phone number is already registered, sign in instead.'
              : message,
          );
        },
      });
  }
}
