import { HttpTestingController } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { errorBody, token } from '../../../testing/fixtures';
import { provideTestApp } from '../../../testing/providers';
import { SessionStore } from '../../core/services/session.store';
import { Login } from './login';

const LOGIN_URL = '/api/customer-auth/login';

describe('Login', () => {
  let fixture: ComponentFixture<Login>;
  let network: HttpTestingController;
  let navigate: jasmine.Spy;

  beforeEach(async () => {
    sessionStorage.clear();
    TestBed.configureTestingModule({ imports: [Login], providers: provideTestApp() });
    fixture = TestBed.createComponent(Login);
    network = TestBed.inject(HttpTestingController);
    navigate = spyOn(TestBed.inject(Router), 'navigateByUrl').and.resolveTo(true);
    await fixture.whenStable();
  });
  afterEach(() => {
    network.verify();
    TestBed.inject(SessionStore).clear();
  });

  const text = () => (fixture.nativeElement as HTMLElement).textContent;
  const submit = async (emailId: string, password: string) => {
    fixture.componentInstance.form.setValue({ emailId, password });
    fixture.nativeElement.querySelector('button[type=submit]').click();
    await fixture.whenStable();
  };

  it('asks for both fields and sends nothing', async () => {
    await submit('', '');
    expect(text()).toContain('Enter your email.');
    expect(text()).toContain('Enter your password.');
  });

  it('refuses a malformed email and a blank password', async () => {
    await submit('not-an-email', '   ');
    expect(text()).toContain('Enter a valid email');
    expect(text()).toContain('Enter your password.');
  });

  it('signs in and opens the requested page', async () => {
    fixture.componentRef.setInput('returnUrl', '/ledger');
    await submit('a@example.com', 'secret');
    network.expectOne(LOGIN_URL).flush({ statusCode: 200, msg: 'x', result: token() });
    expect(TestBed.inject(SessionStore).customerId()).toBe(7);
    expect(navigate).toHaveBeenCalledOnceWith('/ledger');
  });

  it('never leaves the app after signing in', async () => {
    fixture.componentRef.setInput('returnUrl', '//evil.test');
    await submit('a@example.com', 'secret');
    network.expectOne(LOGIN_URL).flush({ statusCode: 200, msg: 'x', result: token() });
    expect(navigate).toHaveBeenCalledOnceWith('/dashboard');
  });

  it('gives the same answer for an unknown email and a wrong password', async () => {
    for (const status of [400, 401]) {
      await submit('a@example.com', 'secret');
      network.expectOne(LOGIN_URL).flush(errorBody(status, 'x'), { status, statusText: 'x' });
      await fixture.whenStable();
      expect(text()).toContain('The email or password is not correct.');
    }
  });
});
