import { HttpClient } from '@angular/common/http';
import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { errorBody, token } from '../../../testing/fixtures';
import { provideTestApp } from '../../../testing/providers';
import { AppError } from '../errors/app-error';
import { SessionStore } from '../services/session.store';

describe('HTTP interceptors', () => {
  let http: HttpClient;
  let network: HttpTestingController;
  let session: SessionStore;
  let navigate: jasmine.Spy;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({ providers: provideTestApp() });
    http = TestBed.inject(HttpClient);
    network = TestBed.inject(HttpTestingController);
    session = TestBed.inject(SessionStore);
    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    session.start(token());
  });
  afterEach(() => {
    session.clear();
    network.verify();
  });

  const fail = (url: string, status: number, body: object | null) => {
    let error!: AppError;
    http.get(url).subscribe({ error: (e: AppError) => (error = e) });
    network.expectOne(url).flush(body, { status, statusText: 'Error' });
    return error;
  };

  it('adds the token to API calls', () => {
    http.get('/api/customer/7').subscribe();
    const { request } = network.expectOne('/api/customer/7');
    expect(request.headers.get('Authorization')).toBe(`Bearer ${session.token()}`);
  });

  it('never sends the token to login or to another host', () => {
    for (const url of ['/api/customer-auth/login', 'https://elsewhere.test/api/x']) {
      http.get(url).subscribe();
      expect(network.expectOne(url).request.headers.has('Authorization')).toBeFalse();
    }
  });

  // The gateway answers 401 without a token and an empty 403 for an expired one.
  for (const status of [401, 403]) {
    it(`ends the session on an empty ${status}`, () => {
      fail('/api/customer/7', status, null);
      expect(session.isAuthenticated()).toBeFalse();
      expect(navigate).toHaveBeenCalledWith(['/login'], {
        queryParams: { reason: 'expired', returnUrl: '/' },
      });
    });
  }

  it('keeps the session when a service refuses with a reason', () => {
    const error = fail(
      '/api/account/x',
      403,
      errorBody(403, 'You can only open an account for yourself.'),
    );
    expect(session.isAuthenticated()).toBeTrue();
    expect(error.kind).toBe('forbidden');
  });

  it('does not treat a wrong password as an ended session', () => {
    const error = fail('/api/customer-auth/login', 401, errorBody(401, 'x'));
    expect(error).toBeInstanceOf(AppError);
    expect(error.kind).toBe('unauthorized');
    expect(navigate).not.toHaveBeenCalled();
  });
});
