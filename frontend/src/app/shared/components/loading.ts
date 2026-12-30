import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'app-loading',
  template: `<span class="spinner-border spinner-border-sm" aria-hidden="true"></span
    >{{ label() }}`,
  host: { role: 'status' },
  styles: `
    :host {
      display: flex;
      align-items: center;
      justify-content: center;
      gap: 0.75rem;
      padding: 2.25rem 1.25rem;
      color: var(--ink-soft);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Loading {
  readonly label = input('Loading…');
}
