import { DestroyRef, inject, signal } from '@angular/core';
import { Observable, Subscription } from 'rxjs';
import { toAppError } from '../errors/app-error';

/**
 * The latest answer of one backend call, for a component that loads it again and again.
 * Create it while the component is being created, so it stops with the component.
 */
export class RemoteData<T> {
  private request?: Subscription;
  private readonly _data = signal<T | null>(null);
  private readonly _loading = signal(false);
  private readonly _error = signal('');

  /** Keeps the previous answer while the next one loads. Null after an error. */
  readonly data = this._data.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly error = this._error.asReadonly();

  constructor() {
    inject(DestroyRef).onDestroy(() => this.request?.unsubscribe());
  }

  /** Cancels the call before it, so a slow old answer never replaces a newer one. */
  load(call: Observable<T>): void {
    this.request?.unsubscribe();
    this._loading.set(true);
    this._error.set('');
    this.request = call.subscribe({
      next: (data) => {
        this._data.set(data);
        this._loading.set(false);
      },
      error: (error: unknown) => {
        this._data.set(null);
        this._error.set(toAppError(error).message);
        this._loading.set(false);
      },
    });
  }

  clear(): void {
    this.request?.unsubscribe();
    this._data.set(null);
    this._loading.set(false);
    this._error.set('');
  }
}
