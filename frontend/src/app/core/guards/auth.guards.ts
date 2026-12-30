import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { SessionStore } from '../services/session.store';

/** Lets signed-in customers through and sends everyone else to the login page. */
export const authGuard: CanActivateFn = (_route, state) =>
  inject(SessionStore).isActive() ||
  inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });

/** Keeps signed-in customers away from the login and registration pages. */
export const guestGuard: CanActivateFn = () =>
  !inject(SessionStore).isActive() || inject(Router).createUrlTree(['/dashboard']);
