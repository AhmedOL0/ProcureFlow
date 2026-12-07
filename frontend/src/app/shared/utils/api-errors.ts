import { HttpErrorResponse } from '@angular/common/http';

import { en, type I18nKey } from '../../core/i18n/en';
import { fr } from '../../core/i18n/fr';
import { getDefaultLanguage, type Language } from '../../core/i18n/language.service';

export interface ApiFailure {
  status: number;
  code: string | null;
  message: string;
  details: Record<string, string>;
}

const catalogs: Record<Language, Record<I18nKey, string>> = { en, fr };

const STATUS_KEYS: Partial<Record<number, I18nKey>> = {
  0: 'error.network',
  401: 'error.sessionExpired',
  403: 'error.forbidden',
  404: 'error.notFound',
};

/** Normalizes Http failures into the backend's ApiError envelope shape. */
export function parseApiFailure(error: unknown): ApiFailure {
  if (error instanceof HttpErrorResponse) {
    const body = (error.error ?? {}) as { code?: unknown; message?: unknown; details?: unknown };
    return {
      status: error.status,
      code: typeof body.code === 'string' ? body.code : null,
      message:
        typeof body.message === 'string' && body.message
          ? body.message
          : fallbackMessage(error.status, getDefaultLanguage()),
      details: isStringMap(body.details) ? body.details : {},
    };
  }
  return { status: 0, code: null, message: fallbackMessage(0, getDefaultLanguage()), details: {} };
}

function isStringMap(value: unknown): value is Record<string, string> {
  if (typeof value !== 'object' || value === null) {
    return false;
  }
  return Object.values(value).every((entry) => typeof entry === 'string');
}

/** Localized generic text for a status, for client-built failures (no HTTP round trip). */
export function fallbackMessage(status: number, lang: Language): string {
  return catalogs[lang][STATUS_KEYS[status] ?? 'error.generic'];
}

/**
 * One formatter for every API failure. Business-rule codes map through the
 * shared i18n catalogs (missing keys fail the build, not the UI); unknown
 * codes keep the server's specific message so a new backend rule still reads
 * as the truth rather than a generic apology.
 */
export function userMessageFor(failure: ApiFailure, lang: Language = getDefaultLanguage()): string {
  if (failure.code) {
    const key = `error.${failure.code}` as I18nKey;
    if (key in en) {
      return catalogs[lang][key];
    }
  }
  if (failure.message) {
    return failure.message;
  }
  return fallbackMessage(failure.status, lang);
}
