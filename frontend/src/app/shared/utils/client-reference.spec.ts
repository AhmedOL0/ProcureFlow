import { describe, expect, it } from 'vitest';

import { newClientReference } from './client-reference';

describe('newClientReference', () => {
  it('prefixes, caps at the contract length and stays unique', () => {
    const first = newClientReference('pay');
    const second = newClientReference('pay');
    expect(first.startsWith('pay-')).toBe(true);
    expect(first.length).toBeLessThanOrEqual(100);
    expect(first).not.toBe(second);
  });

  it('keeps the prefix when the random part would overflow', () => {
    const reference = newClientReference('r'.repeat(98));
    expect(reference.startsWith('r'.repeat(98))).toBe(true);
    expect(reference.length).toBe(100);
  });
});
