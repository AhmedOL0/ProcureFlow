import { describe, expect, it, vi } from 'vitest';
import { of, throwError } from 'rxjs';

import { enrichSuppliers, initialsFor } from './supplier-rows';
import type { SuppliersService } from './suppliers.service';

describe('supplier-rows', () => {
  it('builds avatar initials', () => {
    expect(initialsFor('Acme Parts')).toBe('AP');
    expect(initialsFor('Solo')).toBe('S');
    expect(initialsFor('  ')).toBe('?');
    expect(initialsFor(null)).toBe('?');
  });

  it('enriches a page from one batch summary call', () => {
    const summaries = vi.fn().mockReturnValue(
      of([
        {
          id: 's1',
          primaryContact: { id: 'c1', name: 'Ada', primary: true },
          categories: [],
          averageOnTime: 80,
        },
      ]),
    );
    const service = { summaries } as unknown as SuppliersService;
    let result: unknown;
    enrichSuppliers(service, [{ id: 's1', name: 'Acme' }] as never[]).subscribe(
      (rows) => (result = rows),
    );
    expect(summaries).toHaveBeenCalledWith(['s1']);
    expect(result).toEqual([
      {
        supplier: { id: 's1', name: 'Acme' },
        primaryContact: { id: 'c1', name: 'Ada', primary: true },
        categories: [],
        averageOnTime: 80,
      },
    ]);
  });

  it('keeps rows when the summary read fails', () => {
    const service = {
      summaries: vi.fn().mockReturnValue(throwError(() => new Error('down'))),
    } as unknown as SuppliersService;
    let result: unknown;
    let failed = false;
    enrichSuppliers(service, [{ id: 's1', name: 'Acme' }] as never[]).subscribe({
      next: (rows) => (result = rows),
      error: () => (failed = true),
    });
    expect(failed).toBe(false);
    expect(result).toEqual([
      {
        supplier: { id: 's1', name: 'Acme' },
        primaryContact: null,
        categories: [],
        averageOnTime: null,
      },
    ]);
  });
});
