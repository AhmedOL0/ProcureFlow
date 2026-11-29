import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { environment } from '../../../environments/environment';

interface RuntimeConfig {
  apiUrl?: string;
}

/**
 * Deployment-time API base. The image ships `/assets/config.json` with an
 * empty value; the container entrypoint writes the edge URL from API_URL.
 * A plain build keeps the compiled default. Runs before bootstrap so every
 * service field initializer sees the resolved base.
 */
@Injectable({ providedIn: 'root' })
export class RuntimeConfigService {
  private readonly http = inject(HttpClient);

  async load(): Promise<void> {
    try {
      const config = await firstValueFrom(this.http.get<RuntimeConfig>('/assets/config.json'));
      const apiUrl = config?.apiUrl?.trim();
      if (apiUrl) {
        environment.apiUrl = apiUrl.replace(/\/$/, '');
      }
    } catch {
      // Missing or malformed config: keep the build-time value.
    }
  }
}
