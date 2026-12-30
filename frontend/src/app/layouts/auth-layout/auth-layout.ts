import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

@Component({
  selector: 'app-auth-layout',
  imports: [RouterOutlet],
  template: `
    <main>
      <p class="brand"><img src="favicon.svg" alt="" width="32" height="32" /> Payment Ledger</p>
      <div class="panel panel__body"><router-outlet /></div>
    </main>
  `,
  styles: `
    :host {
      display: grid;
      min-height: 100vh;
      padding: 2rem 1rem;
      place-items: center;
      background: linear-gradient(var(--nav) 0 40vh, transparent 40vh);
    }
    main {
      width: min(27rem, 100%);
    }
    .brand {
      display: flex;
      align-items: center;
      gap: 0.75rem;
      margin-bottom: 1.25rem;
      font-size: 1.25rem;
      font-weight: 600;
      color: #fff;
    }
    .panel {
      padding: 1.75rem;
      box-shadow: 0 0.75rem 2rem rgb(20 38 59 / 12%);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuthLayout {}
