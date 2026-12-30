import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  effect,
  input,
  output,
  viewChild,
} from '@angular/core';

/** A modal built on the native dialog element, which handles focus and the Escape key. */
@Component({
  selector: 'app-confirm-dialog',
  template: `
    <dialog #dialog aria-labelledby="confirm-heading" (cancel)="onCancel($event)">
      <h2 id="confirm-heading">{{ heading() }}</h2>
      <ng-content />
      <div class="actions">
        <button type="button" class="btn btn-quiet" (click)="cancelled.emit()">
          {{ cancelLabel() }}
        </button>
        <button type="button" class="btn btn-primary" (click)="confirmed.emit()">
          {{ confirmLabel() }}
        </button>
      </div>
    </dialog>
  `,
  styles: `
    dialog {
      width: min(30rem, calc(100vw - 2rem));
      padding: 1.5rem;
      border: 0;
      border-radius: 0.75rem;
      color: var(--ink);
      box-shadow: 0 1.5rem 4rem rgb(20 38 59 / 30%);
      &::backdrop {
        background: rgb(20 38 59 / 50%);
      }
    }
    h2 {
      margin-bottom: 0.75rem;
      font-size: 1.2rem;
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      justify-content: flex-end;
      gap: 0.75rem;
      margin-top: 1.25rem;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ConfirmDialog {
  readonly open = input.required<boolean>();
  readonly heading = input.required<string>();
  readonly confirmLabel = input('Confirm');
  readonly cancelLabel = input('Cancel');
  readonly confirmed = output<void>();
  readonly cancelled = output<void>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  constructor() {
    effect(() => {
      const element = this.dialog().nativeElement;
      if (this.open() && !element.open) element.showModal();
      if (!this.open() && element.open) element.close();
    });
  }

  protected onCancel(event: Event): void {
    event.preventDefault();
    this.cancelled.emit();
  }
}
