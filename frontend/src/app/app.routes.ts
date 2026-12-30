import { Routes } from '@angular/router';
import { authGuard, guestGuard } from './core/guards/auth.guards';

export const routes: Routes = [
  // Must come first: both layouts below also match an empty address, and would show no page.
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  {
    path: '',
    loadComponent: () => import('./layouts/auth-layout/auth-layout').then((m) => m.AuthLayout),
    canActivateChild: [guestGuard],
    children: [
      {
        path: 'login',
        title: 'Sign in | Payment Ledger',
        loadComponent: () => import('./features/auth/login').then((m) => m.Login),
      },
      {
        path: 'register',
        title: 'Create a profile | Payment Ledger',
        loadComponent: () => import('./features/auth/register').then((m) => m.Register),
      },
    ],
  },
  {
    path: '',
    loadComponent: () => import('./layouts/main-layout/main-layout').then((m) => m.MainLayout),
    canActivate: [authGuard],
    canActivateChild: [authGuard],
    children: [
      {
        path: 'dashboard',
        title: 'Dashboard | Payment Ledger',
        loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.Dashboard),
      },
      {
        path: 'payments/new',
        title: 'Make payment | Payment Ledger',
        loadComponent: () => import('./features/payments/make-payment').then((m) => m.MakePayment),
      },
      {
        path: 'transactions',
        title: 'Transaction history | Payment Ledger',
        loadComponent: () =>
          import('./features/transactions/transaction-history').then((m) => m.TransactionHistory),
      },
      {
        path: 'transactions/:transCode',
        title: 'Transaction details | Payment Ledger',
        loadComponent: () =>
          import('./features/transactions/transaction-details').then((m) => m.TransactionDetails),
      },
      {
        path: 'ledger',
        title: 'Ledger | Payment Ledger',
        loadComponent: () => import('./features/ledger/ledger').then((m) => m.Ledger),
      },
      {
        path: 'profile',
        title: 'Profile | Payment Ledger',
        loadComponent: () => import('./features/profile/profile').then((m) => m.Profile),
      },
    ],
  },
  { path: '**', redirectTo: 'dashboard' },
];
