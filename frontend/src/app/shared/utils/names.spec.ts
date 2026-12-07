import { describe, expect, it } from 'vitest';

import { humanizeLabel, initialsFor } from './names';

describe('initialsFor', () => {
  it('takes first and last initials', () => {
    expect(initialsFor('Acme Parts')).toBe('AP');
    expect(initialsFor('  bechtle  ag ')).toBe('BA');
    expect(initialsFor('Solo')).toBe('S');
  });

  it('uses the last word for multi-part names', () => {
    expect(initialsFor('Acme Parts Ltd')).toBe('AL');
  });

  it('falls back to a placeholder', () => {
    expect(initialsFor(null)).toBe('?');
    expect(initialsFor('')).toBe('?');
    expect(initialsFor('   ')).toBe('?');
  });
});

describe('humanizeLabel', () => {
  it('title-cases machine strings', () => {
    expect(humanizeLabel('REQUEST_DECIDED')).toBe('Request decided');
    expect(humanizeLabel('purchase_order')).toBe('Purchase order');
  });

  it('normalizes all-caps machine strings', () => {
    expect(humanizeLabel('REQUEST_APPROVED')).toBe('Request approved');
  });

  it('falls back to a dash when empty', () => {
    expect(humanizeLabel(null)).toBe('N/A');
    expect(humanizeLabel('')).toBe('N/A');
  });
});
