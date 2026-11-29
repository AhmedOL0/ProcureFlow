import { getDefaultDateLocale, getDefaultNumberLocale } from '../../core/i18n/language.service';
import { dateFormat, numberFormat } from './intl';

/**
 * Pure formatting helpers shared across features. Kept framework-free so
 * they are unit-testable with Vitest without Angular TestBed.
 */
export function formatMoney(amountMinor: number, currency = 'MAD', locale?: string): string {
  const major = amountMinor / 100;
  return numberFormat(locale ?? getDefaultNumberLocale(), {
    style: 'currency',
    currency,
    minimumFractionDigits: 2,
  }).format(major);
}

export function truncate(text: string, maxLength = 80): string {
  if (text.length <= maxLength) {
    return text;
  }
  return `${text.slice(0, maxLength - 3).trimEnd()}...`;
}

/**
 * Locale-aware decimal with fixed digits (axis labels, lead times, deltas).
 * Pure — covered by Vitest.
 */
export function formatDecimal(value: number, digits = 1, locale?: string): string {
  return numberFormat(locale ?? getDefaultNumberLocale(), {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  }).format(value);
}

/**
 * Short human date for table cells, e.g. "12 Oct 2026". Returns an N/A
 * marker for missing/invalid input — never throws on server strings.
 */
export function formatDate(value: string | null | undefined, locale?: string): string {
  if (!value) {
    return 'N/A';
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return 'N/A';
  }
  return dateFormat(locale ?? getDefaultDateLocale(), {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  }).format(date);
}
