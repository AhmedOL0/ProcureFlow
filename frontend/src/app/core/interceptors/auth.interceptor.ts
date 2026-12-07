import {
  HttpContextToken,
  HttpErrorResponse,
  HttpEvent,
  HttpInterceptorFn,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, Observable, of, switchMap, throwError } from 'rxjs';

import { AuthService } from '../auth/auth.service';

const RETRIED = new HttpContextToken(() => false);
const PUBLIC_AUTH_PATHS = ['/api/v1/auth/login', '/api/v1/auth/register', '/api/v1/auth/refresh'];

/**
 * Attaches the access token, rotates it proactively when it is close to
 * expiry, and rotates it once on 401 (single-flight refresh shared in
 * AuthService). A second 401 means the session is dead: log out and surface
 * the error instead of looping. A failed proactive refresh falls through to
 * the original token; the 401 path then makes the final call, so a transient
 * network blip does not sign the user out.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  if (PUBLIC_AUTH_PATHS.some((path) => req.url.includes(path))) {
    return next(req);
  }
  const token = auth.accessToken();
  if (!token) {
    return next(req);
  }

  const attach = (accessToken: string, retried: boolean) =>
    next(
      req.clone({
        ...(retried ? { context: req.context.set(RETRIED, true) } : {}),
        setHeaders: { Authorization: `Bearer ${accessToken}` },
      }),
    );

  const withRecovery = (outgoing: Observable<HttpEvent<unknown>>) =>
    outgoing.pipe(
      catchError((error: unknown) => {
        if (
          !(error instanceof HttpErrorResponse) ||
          error.status !== 401 ||
          req.context.get(RETRIED)
        ) {
          if (error instanceof HttpErrorResponse && error.status === 401) {
            auth.sessionExpired();
          }
          return throwError(() => error);
        }
        return auth.refreshAccess().pipe(
          switchMap((tokens) => attach(tokens.accessToken, true)),
          catchError((refreshError: unknown) => {
            auth.sessionExpired();
            return throwError(() => refreshError);
          }),
        );
      }),
    );

  if (auth.shouldRefreshAccess()) {
    return auth.refreshAccess().pipe(
      catchError(() => of(null)),
      switchMap((tokens) => withRecovery(attach(tokens?.accessToken ?? token, false))),
    );
  }
  return withRecovery(attach(token, false));
};
