import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { Icon, IconName } from './icon';

type Tone = 'info' | 'success' | 'warning' | 'error';

const TONE_ICONS: Record<Tone, IconName> = {
  info: 'info',
  success: 'success',
  warning: 'warning',
  error: 'failed',
};

/** An inline message. Errors are announced to screen readers at once. */
@Component({
  selector: 'app-message-box',
  imports: [Icon],
  template: `<app-icon [name]="icon()" />
    <div><ng-content /></div>`,
  host: { '[class]': 'tone()', '[attr.role]': 'tone() === "error" ? "alert" : "status"' },
  styles: `
    :host {
      display: flex;
      gap: 0.75rem;
      padding: 0.8rem 1rem;
      border-radius: 0.5rem;
      color: var(--ink);
      background: var(--brand-soft);
    }
    app-icon {
      margin-top: 0.2rem;
      color: var(--brand);
    }
    :host(.success) {
      background: var(--credit-soft);
      app-icon {
        color: var(--credit);
      }
    }
    :host(.warning) {
      background: var(--waiting-soft);
      app-icon {
        color: var(--waiting);
      }
    }
    :host(.error) {
      background: var(--debit-soft);
      app-icon {
        color: var(--debit);
      }
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MessageBox {
  readonly tone = input<Tone>('info');
  protected readonly icon = computed(() => TONE_ICONS[this.tone()]);
}
