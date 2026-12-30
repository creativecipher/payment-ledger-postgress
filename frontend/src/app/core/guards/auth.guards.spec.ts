import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { token } from '../../../testing/fixtures';
import { provideTestApp } from '../../../testing/providers';
import { SessionStore } from '../services/session.store';
import { authGuard, guestGuard } from './auth.guards';

@Component({ template: '' })
class Page {}

describe('route guards', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: provideTestApp([
        { path: 'login', component: Page, canActivate: [guestGuard] },
        { path: 'dashboard', component: Page, canActivate: [authGuard] },
        { path: 'ledger', component: Page, canActivate: [authGuard] },
      ]),
    });
  });
  afterEach(() => TestBed.inject(SessionStore).clear());

  const visit = async (url: string) => {
    await RouterTestingHarness.create(url);
    return TestBed.inject(Router).url;
  };

  it('sends a visitor to login and remembers the page', async () =>
    expect(await visit('/ledger')).toBe('/login?returnUrl=%2Fledger'));

  it('lets a signed-in customer in', async () => {
    TestBed.inject(SessionStore).start(token());
    expect(await visit('/ledger')).toBe('/ledger');
  });

  it('keeps a signed-in customer away from login', async () => {
    TestBed.inject(SessionStore).start(token());
    expect(await visit('/login')).toBe('/dashboard');
  });

  it('treats a saved but expired token as signed out', async () => {
    sessionStorage.setItem('payment-ledger.token', token(7, -5));
    expect(await visit('/dashboard')).toContain('/login');
    expect(sessionStorage.getItem('payment-ledger.token')).toBeNull();
  });
});
