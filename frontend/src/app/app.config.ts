import { ApplicationConfig, APP_INITIALIZER, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';

import { routes } from './app.routes';
import { RuntimeConfigService } from './core/config/runtime-config.service';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { LanguageService } from './core/i18n/language.service';
import { ThemeService } from './core/theme/theme.service';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideHttpClient(withInterceptors([authInterceptor])),
    provideAnimationsAsync(),
    // Resolve the deployment API base before any service is constructed.
    {
      provide: APP_INITIALIZER,
      multi: true,
      useFactory: (config: RuntimeConfigService) => () => config.load(),
      deps: [RuntimeConfigService],
    },
    // Paint the stored/OS theme before first render (no flash). The
    // service itself is CSP-clean: no inline script in index.html.
    {
      provide: APP_INITIALIZER,
      multi: true,
      useFactory: (themes: ThemeService) => () => themes.apply(),
      deps: [ThemeService],
    },
    // Set <html lang> before first render so assistive tech announces
    // the stored (or browser-seeded) language from the first paint.
    {
      provide: APP_INITIALIZER,
      multi: true,
      useFactory: (lang: LanguageService) => () => lang.apply(),
      deps: [LanguageService],
    },
  ],
};
