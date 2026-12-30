import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { EMPTY, catchError, filter } from 'rxjs';
import { AuthenticationService } from '../../core/services/authentication.service';
import { SessionStore } from '../../core/services/session.store';
import { TransactionStore } from '../../core/services/transaction.store';
import { Icon, IconName } from '../../shared/components/icon';

@Component({
  selector: 'app-main-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icon],
  templateUrl: './main-layout.html',
  styleUrl: './main-layout.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown.escape)': 'closeMenus()' },
})
export class MainLayout {
  private readonly auth = inject(AuthenticationService);
  private readonly session = inject(SessionStore);
  protected readonly unsettled = inject(TransactionStore).unsettled;

  protected readonly links: { path: string; label: string; icon: IconName }[] = [
    { path: '/dashboard', label: 'Dashboard', icon: 'dashboard' },
    { path: '/payments/new', label: 'Make Payment', icon: 'pay' },
    { path: '/transactions', label: 'Transaction History', icon: 'history' },
    { path: '/ledger', label: 'Ledger', icon: 'ledger' },
    { path: '/profile', label: 'Profile', icon: 'profile' },
  ];

  protected readonly navOpen = signal(false);
  protected readonly openMenu = signal<'notifications' | 'profile' | null>(null);

  protected readonly email = computed(() => this.session.claims()?.sub ?? '');
  protected readonly name = computed(() => {
    const customer = this.auth.customer();
    return customer
      ? `${customer.firstName ?? ''} ${customer.lastName ?? ''}`.trim()
      : this.email();
  });

  constructor() {
    // Only the name in the top bar depends on this, and the email stands in when it fails.
    this.auth
      .loadCustomer()
      .pipe(
        catchError(() => EMPTY),
        takeUntilDestroyed(),
      )
      .subscribe();
    inject(Router)
      .events.pipe(
        filter((event) => event instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.closeMenus());
  }

  protected toggle(menu: 'notifications' | 'profile'): void {
    this.openMenu.update((open) => (open === menu ? null : menu));
  }

  protected closeMenus(): void {
    this.openMenu.set(null);
    this.navOpen.set(false);
  }

  protected logout(): void {
    this.auth.logout();
  }
}
