import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AuthService } from '../auth/auth.service';

/**
 * Navigation-only gate for the admin surface. The backend still owns
 * authorization (403); this guard keeps a member from landing on a page
 * whose API calls can only fail, and redirects instead of showing a broken
 * screen. Route data lists the authority codes that open the page.
 */
export const adminGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const required = (route.data['authorities'] as string[] | undefined) ?? [];
  if (required.length === 0 || required.some((code) => auth.hasAuthority(code))) {
    return true;
  }
  return router.createUrlTree(['/dashboard']);
};
