import { describe, expect, it } from 'vitest';

import { safeReturnPath } from './url';

describe('safeReturnPath', () => {
  const origin = 'https://app.procureflow.test';

  it('keeps same-origin paths, query strings and hashes', () => {
    expect(safeReturnPath('/requests?q=laptops#top', origin)).toBe('/requests?q=laptops#top');
    expect(safeReturnPath('/dashboard', origin)).toBe('/dashboard');
  });

  it('rejects absolute, protocol-relative and scheme URLs', () => {
    expect(safeReturnPath('https://evil.test/steal', origin)).toBeNull();
    expect(safeReturnPath('//evil.test/steal', origin)).toBeNull();
    expect(safeReturnPath('javascript:alert(1)', origin)).toBeNull();
    expect(safeReturnPath(null, origin)).toBeNull();
    expect(safeReturnPath('', origin)).toBeNull();
  });
});
