import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { LucideAngularModule } from 'lucide-angular';
import { forkJoin } from 'rxjs';

import { AuthService } from '../../../core/auth/auth.service';
import { LanguageService } from '../../../core/i18n/language.service';
import { ConfirmDialogComponent } from '../../../shared/components/confirm-dialog/confirm-dialog.component';
import { MatDialog } from '@angular/material/dialog';
import { EmptyStateComponent } from '../../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../../shared/components/error-state/error-state.component';
import { PageHeaderComponent } from '../../../shared/components/page-header/page-header.component';
import { Trash2, WalletCards } from '../../../shared/icons';
import { ApiFailure, parseApiFailure, userMessageFor } from '../../../shared/utils/api-errors';
import { formatMinor } from '../../../shared/utils/money';
import { formatInstant } from '../../../shared/utils/time';
import { Budget, BudgetsService, Reservation } from '../budgets.service';

/**
 * Budget dossier: allocation, reservation and remainder with the utilization
 * bar, plus every hold approved requests keep on the pot. Deleting is
 * refused by the backend (409) while any reservation holds — the message
 * says so instead of failing silently.
 */
@Component({
  selector: 'app-budget-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterLink,
    MatButtonModule,
    MatTableModule,
    MatProgressSpinnerModule,
    LucideAngularModule,
    PageHeaderComponent,
    EmptyStateComponent,
    ErrorStateComponent,
  ],
  templateUrl: './budget-detail.component.html',
})
export class BudgetDetailComponent {
  private readonly budgets = inject(BudgetsService);
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly dialogs = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  protected readonly lang = inject(LanguageService);

  protected readonly crumbs = computed(() => [
    { label: this.lang.t('bud.crumb'), url: '/budgets' },
    { label: this.pot()?.name ?? this.lang.t('bud.fallbackCrumb') },
  ]);

  protected readonly icons = { trash: Trash2, wallet: WalletCards };
  protected readonly formatMinor = formatMinor;
  protected readonly formatInstant = formatInstant;
  protected readonly canManage = this.auth.hasAuthority('budget:manage');

  protected readonly loading = signal(true);
  protected readonly failure = signal<ApiFailure | null>(null);
  protected readonly problemText = computed(() => {
    const failure = this.failure();
    return failure ? userMessageFor(failure, this.lang.lang()) : '';
  });
  protected readonly pot = signal<Budget | null>(null);
  protected readonly holds = signal<Reservation[]>([]);
  protected readonly deleting = signal(false);
  protected readonly holdColumns = ['request', 'amount', 'held'];

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      this.load(params.get('id') ?? '');
    });
  }

  private load(id: string): void {
    this.loading.set(true);
    this.failure.set(null);
    forkJoin({ pot: this.budgets.get(id), holds: this.budgets.reservations(id) }).subscribe({
      next: ({ pot, holds }) => {
        this.pot.set(pot);
        this.holds.set(holds ?? []);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.failure.set(parseApiFailure(error));
        this.loading.set(false);
      },
    });
  }

  utilization(): number {
    const pot = this.pot();
    const amount = pot?.amountMinor ?? 0;
    if (!pot || amount <= 0) {
      return 0;
    }
    return Math.min(100, ((pot.reservedMinor ?? 0) / amount) * 100);
  }

  backToList(): void {
    void this.router.navigate(['/budgets']);
  }

  confirmDelete(): void {
    const pot = this.pot();
    if (!pot?.id || this.deleting()) {
      return;
    }
    const dialog = this.dialogs.open(ConfirmDialogComponent, {
      width: '420px',
      data: {
        title: this.lang.t('bud.deleteTitle'),
        message: this.lang.tx('bud.deleteMsg', { name: pot.name ?? '', period: pot.period ?? '' }),
        confirmLabel: this.lang.t('bud.deleteConfirm'),
      },
    });
    dialog.afterClosed().subscribe((confirmed) => {
      if (confirmed === true) {
        this.delete(pot.id as string);
      }
    });
  }

  private delete(id: string): void {
    this.deleting.set(true);
    this.budgets.remove(id).subscribe({
      next: () => void this.router.navigate(['/budgets']),
      error: (error: unknown) => {
        this.deleting.set(false);
        this.snack.open(userMessageFor(parseApiFailure(error)), this.lang.t('common.dismiss'), {
          duration: 6000,
        });
      },
    });
  }
}
