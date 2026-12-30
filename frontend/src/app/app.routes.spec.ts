import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { token } from '../testing/fixtures';
import { provideTestApp } from '../testing/providers';
import { routes } from './app.routes';
import { SessionStore } from './core/services/session.store';

describe('app routes', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({ providers: provideTestApp(routes) });
  });
  afterEach(() => TestBed.inject(SessionStore).clear());

  const visit = async (address: string) => {
    const harness = await RouterTestingHarness.create(address);
    const heading = harness.fixture.nativeElement.querySelector('h1')?.textContent;
    return [TestBed.inject(Router).url.split('?')[0], heading];
  };

  for (const address of ['/', '/dashboard', '/no-such-page']) {
    it(`"${address}" shows the login page to a visitor`, async () =>
      expect(await visit(address)).toEqual(['/login', 'Sign in']));

    it(`"${address}" shows the dashboard to a signed-in customer`, async () => {
      TestBed.inject(SessionStore).start(token());
      expect(await visit(address)).toEqual(['/dashboard', 'Dashboard']);
    });
  }
});
