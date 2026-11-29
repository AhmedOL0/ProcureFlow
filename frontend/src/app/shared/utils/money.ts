import { getDefaultNumberLocale } from '../../core/i18n/language.service';
import { numberFormat } from './intl';

/** Major-unit input: digits with an optional dot or comma and 1-2 decimals. */
export const MAJOR_INPUT_PATTERN = /^\d+(?:[.,]\d{1,2})?$/;

/**
 * Parses a user-entered major amount ("25000,50" or "25000.50") without
 * guessing a locale. Returns null for anything the form pattern rejects.
 */
export function parseMajorInput(value: string): number | null {
  const trimmed = value.trim();
  if (!MAJOR_INPUT_PATTERN.test(trimmed)) {
    return null;
  }
  const amount = Number(trimmed.replace(',', '.'));
  return Number.isFinite(amount) ? amount : null;
}

/** Minor-units money for display. Pure — covered by Vitest. */
export function formatMinor(
  amountMinor: number | null | undefined,
  currency = 'MAD',
  locale?: string,
): string {
  if (amountMinor === null || amountMinor === undefined || !Number.isFinite(amountMinor)) {
    return 'N/A';
  }
  try {
    return numberFormat(locale ?? getDefaultNumberLocale(), {
      style: 'currency',
      currency,
      minimumFractionDigits: 2,
    }).format(amountMinor / 100);
  } catch {
    return `${(amountMinor / 100).toFixed(2)} ${currency}`;
  }
}
