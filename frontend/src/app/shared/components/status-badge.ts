import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { TransactionStatus } from '../../core/models/transaction.models';
import { STATUS_VIEWS, UNKNOWN_STATUS } from '../status-view';
import { Icon } from './icon';

@Component({
  selector: 'app-status-badge',
  imports: [Icon],
  template: `<app-icon [name]="view().icon" />{{ view().label }}`,
  host: { '[class]': 'view().tone', '[title]': 'view().hint' },
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 0.375rem;
      padding: 0.2rem 0.6rem;
      border-radius: 1rem;
      font-size: 0.8125rem;
      font-weight: 500;
      white-space: nowrap;
      color: var(--ink-soft);
      background: #edf1f4;
    }
    :host(.good) {
      color: var(--credit);
      background: var(--credit-soft);
    }
    :host(.bad) {
      color: var(--debit);
      background: var(--debit-soft);
    }
    :host(.waiting) {
      color: var(--waiting);
      background: var(--waiting-soft);
    }
    :host(.started) {
      color: var(--brand);
      background: var(--brand-soft);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StatusBadge {
  readonly status = input.required<TransactionStatus>();
  protected readonly view = computed(() => STATUS_VIEWS[this.status()] ?? UNKNOWN_STATUS);
}
