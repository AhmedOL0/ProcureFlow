import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { debounceTime, distinctUntilChanged } from 'rxjs';

import { ProcurementService, RequestItem } from '../procurement.service';
import { Supplier, SuppliersService } from '../../suppliers/suppliers.service';
import { LanguageService } from '../../../core/i18n/language.service';
import { userMessageFor, parseApiFailure } from '../../../shared/utils/api-errors';
import { MAJOR_INPUT_PATTERN, parseMajorInput } from '../../../shared/utils/money';

export interface RequestItemDialogData {
  requestId: string;
  item?: RequestItem;
  /** Request currency, inherited by new lines and shown as the input suffix. */
  currency?: string;
}

/** Add/edit one request line, optionally linked to a workspace supplier. */
@Component({
  selector: 'app-request-item-dialog',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatProgressSpinnerModule],
  templateUrl: './request-item.dialog.html',
})
export class RequestItemDialogComponent {
  private readonly requests = inject(ProcurementService);
  private readonly suppliers = inject(SuppliersService);
  private readonly dialog = inject(MatDialogRef<RequestItemDialogComponent, boolean>);
  protected readonly data = inject<RequestItemDialogData>(MAT_DIALOG_DATA);
  protected readonly lang = inject(LanguageService);
  protected readonly currency = this.data.item?.currency ?? this.data.currency ?? 'MAD';

  readonly form = new FormGroup({
    description: new FormControl(this.data.item?.description ?? '', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(500)],
    }),
    category: new FormControl(this.data.item?.category ?? '', { nonNullable: true }),
    quantity: new FormControl<number>(this.data.item?.quantity ?? 1, {
      nonNullable: true,
      validators: [Validators.required, Validators.min(1)],
    }),
    unitPrice: new FormControl<string>(this.initialPrice(), {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(MAJOR_INPUT_PATTERN)],
    }),
    supplierId: new FormControl<string | null>(this.data.item?.supplierId ?? null),
  });
  readonly supplierSearch = new FormControl('', { nonNullable: true });
  readonly options = signal<Supplier[]>([]);
  readonly supplierTotal = signal(0);
  readonly busy = signal(false);
  readonly failure = signal<string | null>(null);
  private supplierPage = 0;

  constructor() {
    this.supplierSearch
      .valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => {
        this.supplierPage = 0;
        this.loadSuppliers(true);
      });
    this.loadSuppliers(true);
  }

  private loadSuppliers(reset: boolean): void {
    this.suppliers
      .search(null, this.supplierSearch.value, this.supplierPage, 50)
      .subscribe({
        next: (result) => {
          this.options.update((rows) => (reset ? result.rows : [...rows, ...result.rows]));
          this.supplierTotal.set(result.total);
        },
        error: () => undefined,
      });
  }

  loadMoreSuppliers(): void {
    this.supplierPage++;
    this.loadSuppliers(false);
  }

  protected isCreate(): boolean {
    return !this.data.item?.id;
  }

  private initialPrice(): string {
    const minor = this.data.item?.unitPriceMinor ?? 0;
    return (minor / 100).toFixed(2);
  }

  save(): void {
    if (this.form.invalid || this.busy()) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    const value = this.form.getRawValue();
    const body = {
      description: value.description.trim(),
      category: value.category.trim() || undefined,
      quantity: value.quantity,
      unitPriceMinor: Math.round((parseMajorInput(value.unitPrice) ?? 0) * 100),
      currency: this.currency,
    };
    const withSupplier = value.supplierId ? { ...body, supplierId: value.supplierId } : body;
    const request = this.isCreate()
      ? this.requests.addItem(this.data.requestId, withSupplier)
      : this.requests.updateItem(this.data.item?.id ?? '', withSupplier);
    request.subscribe({
      next: () => this.dialog.close(true),
      error: (error: unknown) => {
        this.busy.set(false);
        this.failure.set(userMessageFor(parseApiFailure(error)));
      },
    });
  }
}

export type RequestItemDialogResult = boolean;
