import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { DEFAULT_CURRENCY_CODE, provideZonelessChangeDetection } from '@angular/core';
import { Routes, provideRouter } from '@angular/router';
import { authInterceptor } from '../app/core/interceptors/auth.interceptor';
import { errorInterceptor } from '../app/core/interceptors/error.interceptor';

/** The same HTTP setup as the real app, with a fake network. */
export function provideTestApp(routes: Routes = []) {
  return [
    provideZonelessChangeDetection(),
    provideRouter(routes),
    provideHttpClient(withInterceptors([errorInterceptor, authInterceptor])),
    provideHttpClientTesting(),
    { provide: DEFAULT_CURRENCY_CODE, useValue: 'INR' },
  ];
}
