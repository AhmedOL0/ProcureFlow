import { catchError, map, Observable, of } from 'rxjs';

import { Supplier, SupplierCategory, SupplierContact, SuppliersService } from './suppliers.service';

export { initialsFor } from '../../shared/utils/names';

/** One directory row with everything the table renders, resolved up front. */
export interface SupplierRow {
  supplier: Supplier;
  primaryContact: SupplierContact | null;
  categories: SupplierCategory[];
  averageOnTime: number | null;
}

/**
 * Enriches the whole page with one batch call. A failed summary read keeps
 * the rows and their identity, with empty sections instead of blanking the
 * directory.
 */
export function enrichSuppliers(
  service: SuppliersService,
  suppliers: Supplier[],
): Observable<SupplierRow[]> {
  const ids = suppliers
    .map((supplier) => supplier.id)
    .filter((id): id is string => !!id);
  if (ids.length === 0) {
    return of(
      suppliers.map((supplier) => ({
        supplier,
        primaryContact: null,
        categories: [],
        averageOnTime: null,
      })),
    );
  }
  return service.summaries(ids).pipe(
    catchError(() => of([])),
    map((summaries) => {
      const rows = Array.isArray(summaries) ? summaries : [];
      const byId = new Map(rows.map((summary) => [summary.id, summary]));
      return suppliers.map((supplier) => {
        const summary = supplier.id ? byId.get(supplier.id) : undefined;
        return {
          supplier,
          primaryContact: summary?.primaryContact ?? null,
          categories: summary?.categories ?? [],
          averageOnTime: summary?.averageOnTime ?? null,
        };
      });
    }),
  );
}
