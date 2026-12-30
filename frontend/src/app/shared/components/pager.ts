import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { Page } from '../../core/models/api.models';

@Component({
  selector: 'app-pager',
  template: `
    <span class="soft" aria-live="polite">
      {{ firstRow() }} to {{ firstRow() + page().items.length - 1 }} of {{ page().total }}
    </span>
    <label>
      Rows
      <select #choice class="form-select form-select-sm" (change)="sizeChange.emit(+choice.value)">
        @for (option of [10, 25, 50]; track option) {
          <option [value]="option" [selected]="option === size()">{{ option }}</option>
        }
      </select>
    </label>
    <button
      type="button"
      class="btn btn-sm btn-quiet"
      [disabled]="page().page <= 1"
      (click)="pageChange.emit(page().page - 1)"
    >
      Previous
    </button>
    <button
      type="button"
      class="btn btn-sm btn-quiet"
      [disabled]="page().page >= page().pageCount"
      (click)="pageChange.emit(page().page + 1)"
    >
      Next
    </button>
  `,
  styles: `
    :host {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.75rem;
      padding: 0.85rem 1.25rem;
      border-top: 1px solid var(--line);
    }
    span {
      margin-right: auto;
    }
    label {
      display: flex;
      align-items: center;
      gap: 0.5rem;
      font-size: 0.875rem;
    }
    select {
      width: auto;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Pager {
  readonly page = input.required<Page<unknown>>();
  readonly size = input.required<number>();
  readonly pageChange = output<number>();
  readonly sizeChange = output<number>();

  protected readonly firstRow = computed(() => (this.page().page - 1) * this.size() + 1);
}
