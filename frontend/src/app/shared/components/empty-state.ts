import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { Icon, IconName } from './icon';

@Component({
  selector: 'app-empty-state',
  imports: [Icon],
  template: `
    <app-icon [name]="icon()" />
    <strong>{{ title() }}</strong>
    <div class="soft"><ng-content /></div>
  `,
  styles: `
    :host {
      display: grid;
      justify-items: center;
      gap: 0.5rem;
      padding: 2.25rem 1.25rem;
      text-align: center;
    }
    app-icon {
      font-size: 1.6rem;
      color: #8a99a8;
    }
    strong {
      font-weight: 600;
    }
    div {
      max-width: 34rem;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EmptyState {
  readonly title = input.required<string>();
  readonly icon = input<IconName>('empty');
}
