import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injector, inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { isSessionRejected } from '../errors/app-error';
import { AuthenticationService } from '../services/authentication.service';
import { SessionStore } from '../services/session.store';

/** The only two addresses the gateway leaves open (RouteValidator in the backend). */
const PUBLIC_PATHS = ['/customer/register-customer', '/customer-auth/login'];

/** Adds the token to API calls, and ends the session when the gateway no longer accepts it. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const isApiCall = request.url.startsWith(`${environment.apiUrl}/`);
  const isPublic = PUBLIC_PATHS.some((path) => request.url === environment.apiUrl + path);
  if (!isApiCall || isPublic) return next(request);

  const token = inject(SessionStore).token();
  const injector = inject(Injector);
  const authorized = token
    ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : request;

  return next(authorized).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && isSessionRejected(error)) {
        injector.get(AuthenticationService).endExpiredSession();
      }
      return throwError(() => error);
    }),
  );
};
