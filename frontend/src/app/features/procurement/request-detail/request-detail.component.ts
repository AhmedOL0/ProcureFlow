import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { LucideAngularModule } from 'lucide-angular';
import { forkJoin } from 'rxjs';

import { AuthService } from '../../../core/auth/auth.service';
import { Budget, BudgetContextService } from '../budget.service';
import type { I18nKey } from '../../../core/i18n/en';
import { LanguageService } from '../../../core/i18n/language.service';
import {
  ConfirmDialogComponent,
  ConfirmDialogData,
} from '../../../shared/components/confirm-dialog/confirm-dialog.component';
import { EmptyStateComponent } from '../../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../../shared/components/error-state/error-state.component';
import { PageHeaderComponent } from '../../../shared/components/page-header/page-header.component';
import { StatusBadgeComponent } from '../../../shared/components/status-badge/status-badge.component';
import { FileText, Pencil, Plus, Trash2 } from '../../../shared/icons';
import {
  ApiFailure,
  fallbackMessage,
  parseApiFailure,
  userMessageFor,
} from '../../../shared/utils/api-errors';
import { getDefaultLanguage } from '../../../core/i18n/language.service';
import { runDownload } from '../../../shared/utils/download';
import { formatMinor } from '../../../shared/utils/money';
import { slaStatus } from '../../../shared/utils/time';
import { SuppliersService } from '../../suppliers/suppliers.service';
import {
  ApprovalState,
  Decision,
  ProcurementService,
  PurchaseRequest,
  RequestItem,
} from '../procurement.service';
import {
  DecideDialogComponent,
  DecideDialogData,
  DecideDialogResult,
} from '../dialogs/decide.dialog';
import {
  RequestItemDialogComponent,
  RequestItemDialogData,
  RequestItemDialogResult,
} from '../dialogs/request-item.dialog';
import {
  RequestFormDialogComponent,
  RequestFormData,
  RequestFormResult,
} from '../dialogs/request-form.dialog';

/**
 * Request file: the draft → submit → decide story on one screen. Items are
 * editable while DRAFT; submit needs at least one line; approve/reject is
 * offered to approvers and delegates (the backend adjudicates 403s with a
 * message). Approving reserves the monthly budget in the same transaction —
 * the decision card says so because the backend guarantees it.
 */
@Component({
  selector: 'app-request-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterLink,
    MatButtonModule,
    MatProgressSpinnerModule,
    MatSnackBarModule,
    LucideAngularModule,
    PageHeaderComponent,
    StatusBadgeComponent,
    EmptyStateComponent,
    ErrorStateComponent,
  ],
  templateUrl: './request-detail.component.html',
  styleUrl: './request-detail.component.scss',
})
export class RequestDetailComponent {
  private readonly requests = inject(ProcurementService);
  private readonly suppliers = inject(SuppliersService);
  private readonly budgets = inject(BudgetContextService);
  private readonly auth = inject(AuthService);
  private readonly dialogs = inject(MatDialog);
  private readonly snacks = inject(MatSnackBar);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  protected readonly lang = inject(LanguageService);

  protected readonly icons = { file: FileText, pencil: Pencil, plus: Plus, trash: Trash2 };
  protected readonly formatMinor = formatMinor;

  protected readonly loading = signal(true);
  protected readonly acting = signal(false);
  protected readonly busyExport = signal(false);
  protected readonly exportError = signal<string | null>(null);
  protected readonly failure = signal<ApiFailure | null>(null);
  protected readonly actionFailure = signal<ApiFailure | null>(null);
  protected readonly request = signal<PurchaseRequest | null>(null);
  protected readonly decision = signal<Decision | null>(null);
  protected readonly lane = signal<ApprovalState | null>(null);
  protected readonly budget = signal<Budget | 'missing' | null>(null);
  protected readonly canSeeBudget = this.auth.hasAuthority('budget:read');
  protected readonly supplierNames = signal(new Map<string, string>());

  protected readonly isDraft = computed(() => this.request()?.status === 'DRAFT');
  protected readonly isSubmitted = computed(() => this.request()?.status === 'SUBMITTED');
  protected readonly canEdit = computed(() => {
    const request = this.request();
    const user = this.auth.currentUser();
    return (
      !!request &&
      request.status === 'DRAFT' &&
      !!user &&
      (user.id === request.requesterId || this.auth.hasAuthority('tenant:admin'))
    );
  });
  protected readonly canDecide = computed(() => {
    const request = this.request();
    const user = this.auth.currentUser();
    if (!request || !user || request.requesterId === user.id) {
      // Four-eyes: the backend rejects self-approval, so never offer it.
      return false;
    }
    return (
      this.auth.hasAuthority('procurement:approve') || this.auth.hasAuthority('procurement:request')
    );
  });
  protected readonly supplierNameFor = computed(() => {
    const names = this.supplierNames();
    return (supplierId: string | null | undefined): string => {
      if (!supplierId) {
        return 'N/A';
      }
      return names.get(supplierId) ?? '...';
    };
  });

  protected readonly sla = computed(() => slaStatus(this.lane()?.dueAt ?? null));

  protected slaTone(): string {
    switch (this.sla()) {
      case 'overdue':
        return 'pf-badge--danger';
      case 'soon':
        return 'pf-badge--warning';
      default:
        return 'pf-badge--neutral';
    }
  }

  protected readonly hasJustification = computed(() => !!this.request()?.description?.trim());

  /**
   * Budget impact if this request were approved now: reserved plus this
   * request against the month pot. Pure arithmetic over loaded rows —
   * the authoritative reservation still happens server-side on approve.
   */
  protected readonly budgetImpact = computed(() => {
    const pot = this.budget();
    const request = this.request();
    if (!pot || pot === 'missing' || !request) {
      return null;
    }
    const amount = pot.amountMinor ?? 0;
    if (amount <= 0) {
      return null;
    }
    const reserved = pot.reservedMinor ?? 0;
    const total = request.totalMinor ?? 0;
    const used = Math.min(100, ((reserved + total) / amount) * 100);
    return { reserved, total, remaining: pot.remainingMinor ?? 0, used };
  });

  private readonly routeId = signal(this.route.snapshot.paramMap.get('id') ?? '');

  private requestId(): string {
    return this.routeId();
  }

  protected crumbsFor(title: string | null | undefined): { label: string; url?: string }[] {
    return [
      { label: this.lang.t('req.crumbAll'), url: '/requests' },
      { label: title ?? this.lang.t('req.fallbackCrumb') },
    ];
  }

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      this.routeId.set(params.get('id') ?? '');
      this.reload();
    });
  }

  reload(): void {
    const id = this.requestId();
    if (!id) {
      this.failure.set({
        status: 404,
        code: null,
        message: fallbackMessage(404, getDefaultLanguage()),
        details: {},
      });
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    this.failure.set(null);
    this.actionFailure.set(null);
    this.requests.get(id).subscribe({
      next: (request) => {
        this.request.set(request);
        this.loading.set(false);
        this.loadDecision(id);
        this.loadLane(id);
        this.loadBudget();
        this.resolveSupplierNames(request.items ?? []);
      },
      error: (error: unknown) => {
        this.failure.set(parseApiFailure(error));
        this.loading.set(false);
      },
    });
  }

  protected failureMessage(): string {
    const failure = this.failure();
    return failure ? userMessageFor(failure) : '';
  }

  protected actionFailureMessage(): string {
    const failure = this.actionFailure();
    return failure ? userMessageFor(failure) : '';
  }

  private loadDecision(id: string): void {
    this.decision.set(null);
    this.requests.decisionFor(id).subscribe({
      next: (decision) => this.decision.set(decision),
      error: () => undefined,
    });
  }

  private loadLane(id: string): void {
    this.lane.set(null);
    this.requests.approvalState(id).subscribe({
      next: (state) => this.lane.set(state),
      error: () => undefined,
    });
  }

  /** Current-month pot for the budget card; 'missing' means no governance configured. */
  private loadBudget(): void {
    this.budget.set(null);
    if (!this.canSeeBudget) {
      return;
    }
    this.budgets.pots(this.budgets.currentPeriodUtc()).subscribe({
      next: (pots) => this.budget.set(pots.length > 0 && pots[0] ? pots[0] : 'missing'),
      error: () => this.budget.set('missing'),
    });
  }

  protected historyEntries(): { label: string; at: string | null | undefined }[] {
    const request = this.request();
    const verdict = this.decision();
    return [
      { label: this.lang.t('req.histCreated'), at: request?.createdAt },
      { label: this.lang.t('req.histSubmitted'), at: request?.submittedAt },
      { label: this.lang.t('req.histDecided'), at: verdict?.createdAt },
    ];
  }

  protected readableDate(at: string | null | undefined): string {
    if (!at) {
      return 'N/A';
    }
    const date = new Date(at);
    return Number.isNaN(date.getTime()) ? 'N/A' : date.toLocaleString(this.lang.dateLocale());
  }

  private announceKey(key: I18nKey): void {
    this.snacks.open(this.lang.t(key), this.lang.t('common.dismiss'), { duration: 4000 });
  }

  private resolveSupplierNames(items: RequestItem[]): void {
    const ids = [...new Set(items.map((i) => i.supplierId).filter((id): id is string => !!id))];
    if (ids.length === 0) {
      this.supplierNames.set(new Map());
      return;
    }
    forkJoin(ids.map((id) => this.suppliers.get(id))).subscribe({
      next: (suppliers) => {
        const names = new Map<string, string>();
        for (const supplier of suppliers) {
          if (supplier.id) {
            names.set(supplier.id, supplier.name ?? '?');
          }
        }
        this.supplierNames.set(names);
      },
      error: () => undefined,
    });
  }

  openEdit(): void {
    const current = this.request();
    if (!current) {
      return;
    }
    const dialog = this.dialogs.open<
      RequestFormDialogComponent,
      RequestFormData,
      RequestFormResult
    >(RequestFormDialogComponent, { width: '480px', data: { mode: 'edit', request: current } });
    dialog.afterClosed().subscribe((saved) => {
      if (saved) {
        this.reload();
      }
    });
  }

  confirmDelete(): void {
    const current = this.request();
    if (!current?.id) {
      return;
    }
    const dialog = this.dialogs.open<ConfirmDialogComponent, ConfirmDialogData, boolean>(
      ConfirmDialogComponent,
      {
        width: '400px',
        data: {
          title: this.lang.tx('req.deleteTitle', { title: current.title ?? '' }),
          message: this.lang.t('req.deleteMsg'),
          confirmLabel: this.lang.t('req.deleteConfirm'),
        },
      },
    );
    dialog.afterClosed().subscribe((confirmed) => {
      if (confirmed === true && current.id) {
        this.requests.remove(current.id).subscribe({
          next: () => void this.router.navigate(['/requests']),
          error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
        });
      }
    });
  }

  /** Printable dossier as PDF; failures show inline below the header. */
  downloadPdf(): void {
    const current = this.request();
    if (!current?.id) {
      return;
    }
    runDownload(
      this.requests.document(current.id),
      this.busyExport,
      this.exportError,
      (error: unknown) => userMessageFor(parseApiFailure(error)),
    );
  }

  submit(): void {
    const current = this.request();
    if (!current?.id || this.acting()) {
      return;
    }
    this.acting.set(true);
    this.actionFailure.set(null);
    this.requests.submit(current.id).subscribe({
      next: () => {
        this.acting.set(false);
        this.announceKey('req.submittedSnack');
        this.reload();
      },
      error: (error: unknown) => {
        this.acting.set(false);
        this.actionFailure.set(parseApiFailure(error));
      },
    });
  }

  cancel(): void {
    const current = this.request();
    if (!current?.id || this.acting()) {
      return;
    }
    const dialog = this.dialogs.open<ConfirmDialogComponent, ConfirmDialogData, boolean>(
      ConfirmDialogComponent,
      {
        width: '400px',
        data: {
          title: this.lang.tx('req.cancelTitle', { title: current.title ?? '' }),
          message: this.lang.t('req.cancelMsg'),
          confirmLabel: this.lang.t('req.cancelConfirm'),
        },
      },
    );
    dialog.afterClosed().subscribe((confirmed) => {
      if (confirmed !== true || !current.id || this.acting()) {
        return;
      }
      this.acting.set(true);
      this.actionFailure.set(null);
      this.requests.cancel(current.id).subscribe({
        next: () => {
          this.acting.set(false);
          this.announceKey('req.cancelledSnack');
          this.reload();
        },
        error: (error: unknown) => {
          this.acting.set(false);
          this.actionFailure.set(parseApiFailure(error));
        },
      });
    });
  }

  decide(approved: boolean): void {
    const current = this.request();
    if (!current?.id) {
      return;
    }
    const dialog = this.dialogs.open<DecideDialogComponent, DecideDialogData, DecideDialogResult>(
      DecideDialogComponent,
      { width: '440px', data: { approved, title: current.title ?? '' } },
    );
    dialog.afterClosed().subscribe((result) => {
      if (!result || !current.id || this.acting()) {
        return;
      }
      this.acting.set(true);
      this.actionFailure.set(null);
      this.requests.decide(current.id, approved, result.comment).subscribe({
        next: () => {
          this.acting.set(false);
          this.announceKey(approved ? 'req.approvedSnack' : 'req.rejectedSnack');
          this.reload();
        },
        error: (error: unknown) => {
          this.acting.set(false);
          this.actionFailure.set(parseApiFailure(error));
        },
      });
    });
  }

  openItem(item?: RequestItem): void {
    const current = this.request();
    if (!current?.id) {
      return;
    }
    const dialog = this.dialogs.open<
      RequestItemDialogComponent,
      RequestItemDialogData,
      RequestItemDialogResult
    >(RequestItemDialogComponent, {
      width: '520px',
      data: { requestId: current.id, item, currency: current.currency ?? 'MAD' },
    });
    dialog.afterClosed().subscribe((saved) => {
      if (saved) {
        this.reload();
      }
    });
  }

  removeItem(item: RequestItem): void {
    if (!item.id) {
      return;
    }
    const dialog = this.dialogs.open<ConfirmDialogComponent, ConfirmDialogData, boolean>(
      ConfirmDialogComponent,
      {
        width: '400px',
        data: {
          title: this.lang.tx('req.removeItemTitle', { item: item.description ?? '' }),
          message: this.lang.t('req.removeItemMsg'),
          confirmLabel: this.lang.t('req.removeItemConfirm'),
        },
      },
    );
    dialog.afterClosed().subscribe((confirmed) => {
      if (confirmed !== true || !item.id) {
        return;
      }
      this.actionFailure.set(null);
      this.requests.removeItem(item.id).subscribe({
        next: () => this.reload(),
        error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
      });
    });
  }
}
