import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { debounceTime, distinctUntilChanged } from 'rxjs';

import { OrderService } from '../orders.service';
import { LanguageService } from '../../../core/i18n/language.service';
import { ProcurementService, PurchaseRequest } from '../../procurement/procurement.service';
import { Supplier, SuppliersService } from '../../suppliers/suppliers.service';
import { userMessageFor, parseApiFailure } from '../../../shared/utils/api-errors';

const PAGE_SIZE = 50;

/**
 * Start an order from an approved request. Only APPROVED requests are
 * offered — approving never creates the order by itself. Callers may pass
 * `{ supplierId }` (e.g. a supplier row's "Order" action) to pre-select
 * the vendor; the select stays editable. Both pickers search server-side
 * and page beyond the first 50 records.
 */
@Component({
  selector: 'app-create-order-dialog',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatProgressSpinnerModule,
  ],
  templateUrl: './create-order.dialog.html',
})
export class CreateOrderDialogComponent {
  private readonly orders = inject(OrderService);
  private readonly requests = inject(ProcurementService);
  private readonly suppliers = inject(SuppliersService);
  private readonly dialog = inject(MatDialogRef<CreateOrderDialogComponent, CreateOrderDialogResult>);
  private readonly preset = inject<CreateOrderDialogData>(MAT_DIALOG_DATA, { optional: true });
  protected readonly lang = inject(LanguageService);

  readonly requestControl = new FormControl<string>('', {
    nonNullable: true,
    validators: [Validators.required],
  });
  readonly supplierControl = new FormControl<string>('', {
    nonNullable: true,
    validators: [Validators.required],
  });
  readonly requestSearch = new FormControl('', { nonNullable: true });
  readonly supplierSearch = new FormControl('', { nonNullable: true });
  readonly approved = signal<PurchaseRequest[]>([]);
  readonly vendors = signal<Supplier[]>([]);
  readonly requestTotal = signal(0);
  readonly supplierTotal = signal(0);
  readonly busy = signal(false);
  readonly failure = signal<string | null>(null);
  private requestPage = 0;
  private supplierPage = 0;
  private presetHandled = false;

  constructor() {
    this.requestSearch
      .valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => {
        this.requestPage = 0;
        this.loadRequests(true);
      });
    this.supplierSearch
      .valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => {
        this.supplierPage = 0;
        this.loadSuppliers(true);
      });
    this.loadRequests(true);
    this.loadSuppliers(true);
  }

  private loadRequests(reset: boolean): void {
    this.requests
      .list('APPROVED', this.requestSearch.value, this.requestPage, PAGE_SIZE)
      .subscribe({
        next: (result) => {
          this.approved.update((rows) => (reset ? result.rows : [...rows, ...result.rows]));
          this.requestTotal.set(result.total);
        },
        error: (error: unknown) => this.failure.set(userMessageFor(parseApiFailure(error))),
      });
  }

  loadMoreRequests(): void {
    this.requestPage++;
    this.loadRequests(false);
  }

  private loadSuppliers(reset: boolean): void {
    this.suppliers
      .search(null, this.supplierSearch.value, this.supplierPage, PAGE_SIZE)
      .subscribe({
        next: (result) => {
          const rows = reset ? result.rows : [...this.vendors(), ...result.rows];
          this.supplierTotal.set(result.total);
          this.vendors.set(rows);
          const presetId = this.preset?.supplierId;
          // Preset only on the first load; later searches must not snap the
          // select back to the vendor the caller passed in.
          if (reset && !this.presetHandled && presetId) {
            this.presetHandled = true;
            if (rows.some((vendor) => vendor.id === presetId)) {
              this.supplierControl.setValue(presetId);
            } else {
              this.suppliers.get(presetId).subscribe({
                next: (vendor) => {
                  this.vendors.set([vendor, ...rows]);
                  this.supplierControl.setValue(presetId);
                },
              });
            }
          }
        },
        error: () => undefined,
      });
  }

  loadMoreSuppliers(): void {
    this.supplierPage++;
    this.loadSuppliers(false);
  }

  save(): void {
    if (!this.requestControl.value || !this.supplierControl.value || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    this.orders.create(this.requestControl.value, this.supplierControl.value).subscribe({
      next: (order) => this.dialog.close({ id: order.id ?? null }),
      error: (error: unknown) => {
        this.busy.set(false);
        this.failure.set(userMessageFor(parseApiFailure(error)));
      },
    });
  }
}

export interface CreateOrderDialogResult {
  id: string | null;
}

export interface CreateOrderDialogData {
  supplierId?: string | null;
}
