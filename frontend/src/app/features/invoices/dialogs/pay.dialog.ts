import { Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';

import { formatMinor, MAJOR_INPUT_PATTERN, parseMajorInput } from '../../../shared/utils/money';
import { LanguageService } from '../../../core/i18n/language.service';

export interface PayDialogData {
  remaining: number;
  currency: string;
}

/** Record a payment up to the remaining balance. Overpaying is rejected. */
@Component({
  selector: 'app-pay-dialog',
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatProgressSpinnerModule],
  templateUrl: './pay.dialog.html',
})
export class PayDialogComponent {
  private readonly dialog = inject(MatDialogRef<PayDialogComponent, PayDialogResult>);
  protected readonly data = inject<PayDialogData>(MAT_DIALOG_DATA);
  protected readonly lang = inject(LanguageService);

  readonly amount = new FormControl<string>('', {
    nonNullable: true,
    validators: [Validators.required, Validators.pattern(MAJOR_INPUT_PATTERN)],
  });
  readonly busy = signal(false);
  readonly failure = signal<string | null>(null);
  protected readonly formatMinor = formatMinor;

  save(): void {
    if (this.amount.invalid || this.busy()) {
      this.amount.markAsTouched();
      return;
    }
    const amountMinor = Math.round((parseMajorInput(this.amount.value) ?? 0) * 100);
    if (amountMinor < 1) {
      this.amount.setErrors({ min: true });
      this.amount.markAsTouched();
      return;
    }
    if (amountMinor > this.data.remaining) {
      this.failure.set(
        this.lang.tx('inv.overpay', {
          x: formatMinor(this.data.remaining, this.data.currency),
        }),
      );
      return;
    }
    this.busy.set(true);
    this.dialog.close({ amountMinor });
  }
}

export interface PayDialogResult {
  amountMinor: number;
}
