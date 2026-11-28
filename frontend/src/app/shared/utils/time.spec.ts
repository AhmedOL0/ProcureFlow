import { describe, expect, it } from 'vitest';

import { formatInstant, slaStatus, timeAgo } from './time';

describe('formatInstant', () => {
  it('returns an N/A marker for missing or invalid input', () => {
    expect(formatInstant(null)).toBe('N/A');
    expect(formatInstant(undefined)).toBe('N/A');
    expect(formatInstant('')).toBe('N/A');
    expect(formatInstant('not-a-date')).toBe('N/A');
  });

  it('renders real timestamps readably', () => {
    const rendered = formatInstant('2026-10-10T01:22:39.678Z');
    expect(rendered).not.toBe('N/A');
    expect(rendered).toContain('2026');
  });
});

describe('timeAgo', () => {
  const now = Date.parse('2026-10-11T12:00:00.000Z');

  it('returns an N/A marker for missing or invalid input', () => {
    expect(timeAgo(null, now)).toBe('N/A');
    expect(timeAgo(undefined, now)).toBe('N/A');
    expect(timeAgo('', now)).toBe('N/A');
    expect(timeAgo('not-a-date', now)).toBe('N/A');
  });

  it('scales from now to days, then falls back to absolute', () => {
    expect(timeAgo('2026-10-11T11:59:40.000Z', now)).toBe('now');
    expect(timeAgo('2026-10-11T11:59:00.000Z', now)).toBe('1 minute ago');
    expect(timeAgo('2026-10-11T11:30:00.000Z', now)).toBe('30 minutes ago');
    expect(timeAgo('2026-10-11T11:00:00.000Z', now)).toBe('1 hour ago');
    expect(timeAgo('2026-10-11T04:00:00.000Z', now)).toBe('8 hours ago');
    expect(timeAgo('2026-10-10T12:00:00.000Z', now)).toBe('yesterday');
    expect(timeAgo('2026-10-08T12:00:00.000Z', now)).toBe('3 days ago');
    expect(timeAgo('2026-10-01T12:00:00.000Z', now)).toContain('2026');
  });

  it('treats future timestamps as now', () => {
    expect(timeAgo('2026-10-11T12:05:00.000Z', now)).toBe('now');
  });
});

describe('slaStatus', () => {
  const now = Date.parse('2026-10-11T12:00:00.000Z');

  it('buckets deadlines around now', () => {
    expect(slaStatus(null, now)).toBe('none');
    expect(slaStatus('', now)).toBe('none');
    expect(slaStatus('not-a-date', now)).toBe('none');
    expect(slaStatus('2026-10-11T11:00:00.000Z', now)).toBe('overdue');
    expect(slaStatus('2026-10-11T12:00:00.000Z', now)).toBe('overdue');
    expect(slaStatus('2026-10-11T18:00:00.000Z', now)).toBe('soon');
    expect(slaStatus('2026-10-13T12:00:00.000Z', now)).toBe('calm');
  });
});
