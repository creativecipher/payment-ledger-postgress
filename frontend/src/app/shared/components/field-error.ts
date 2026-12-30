import { Component, input } from '@angular/core';
import { AbstractControl } from '@angular/forms';

/** Shows the first problem of a form control once the person has left it or tried to submit. */
@Component({
  selector: 'app-field-error',
  template: `
    @if (message(); as text) {
      <p>{{ text }}</p>
    }
  `,
  host: { 'aria-live': 'polite' },
  styles: `
    p {
      margin: 0.3rem 0 0;
      font-size: 0.85rem;
      color: var(--debit);
    }
  `,
})
export class FieldError {
  readonly control = input.required<AbstractControl>();
  /** One message for each validator key. */
  readonly messages = input.required<Record<string, string>>();

  // A plain method, because form controls are not signals.
  protected message(): string | null {
    const { touched, errors } = this.control();
    if (!touched || !errors) return null;
    return this.messages()[Object.keys(errors)[0]] ?? 'Check this value.';
  }
}
