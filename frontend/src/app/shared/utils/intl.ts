/**
 * Memoized Intl formatters. Table cells and chart tooltips format the same
 * currency or date hundreds of times per render; constructing a formatter
 * per call is measurable in profiles. The cache key is locale + options,
 * and the catalog-driven locale always comes from one of two values.
 */

const numberFormats = new Map<string, Intl.NumberFormat>();
const dateFormats = new Map<string, Intl.DateTimeFormat>();
const relativeFormats = new Map<string, Intl.RelativeTimeFormat>();

function key(locale: string, options: object): string {
  return `${locale}|${JSON.stringify(options)}`;
}

export function numberFormat(
  locale: string,
  options: Intl.NumberFormatOptions,
): Intl.NumberFormat {
  const cacheKey = key(locale, options);
  let formatter = numberFormats.get(cacheKey);
  if (!formatter) {
    formatter = new Intl.NumberFormat(locale, options);
    numberFormats.set(cacheKey, formatter);
  }
  return formatter;
}

export function dateFormat(
  locale: string,
  options: Intl.DateTimeFormatOptions,
): Intl.DateTimeFormat {
  const cacheKey = key(locale, options);
  let formatter = dateFormats.get(cacheKey);
  if (!formatter) {
    formatter = new Intl.DateTimeFormat(locale, options);
    dateFormats.set(cacheKey, formatter);
  }
  return formatter;
}

export function relativeFormat(
  locale: string,
  options?: Intl.RelativeTimeFormatOptions,
): Intl.RelativeTimeFormat {
  const cacheKey = key(locale, options ?? {});
  let formatter = relativeFormats.get(cacheKey);
  if (!formatter) {
    formatter = new Intl.RelativeTimeFormat(locale, options);
    relativeFormats.set(cacheKey, formatter);
  }
  return formatter;
}
