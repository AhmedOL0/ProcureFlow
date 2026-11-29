import { describe, expect, it } from 'vitest';

import { dateFormat, numberFormat, relativeFormat } from './intl';

describe('intl formatter cache', () => {
  it('reuses a formatter for the same locale and options', () => {
    const options: Intl.NumberFormatOptions = { style: 'currency', currency: 'MAD' };
    expect(numberFormat('en-MA', options)).toBe(numberFormat('en-MA', { ...options }));
    expect(dateFormat('en-GB', { dateStyle: 'medium' })).toBe(
      dateFormat('en-GB', { dateStyle: 'medium' }),
    );
    expect(relativeFormat('fr-FR', { numeric: 'auto' })).toBe(
      relativeFormat('fr-FR', { numeric: 'auto' }),
    );
  });

  it('keeps locales and option sets apart', () => {
    const currency: Intl.NumberFormatOptions = { style: 'currency', currency: 'MAD' };
    expect(numberFormat('en-MA', currency)).not.toBe(numberFormat('fr-MA', currency));
    expect(numberFormat('en-MA', currency)).not.toBe(
      numberFormat('en-MA', { ...currency, minimumFractionDigits: 0 }),
    );
  });
});
