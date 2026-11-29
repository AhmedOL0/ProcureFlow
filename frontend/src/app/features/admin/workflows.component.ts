import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { LucideAngularModule } from 'lucide-angular';
import { debounceTime, distinctUntilChanged, forkJoin } from 'rxjs';

import { AuthService } from '../../core/auth/auth.service';
import type { I18nKey } from '../../core/i18n/en';
import { LanguageService } from '../../core/i18n/language.service';
import { ConfirmDialogComponent, ConfirmDialogData } from '../../shared/components/confirm-dialog/confirm-dialog.component';
import { EmptyStateComponent } from '../../shared/components/empty-state/empty-state.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header.component';
import { ScrollText } from '../../shared/icons';
import { ApiFailure, parseApiFailure, userMessageFor } from '../../shared/utils/api-errors';
import { formatMinor, MAJOR_INPUT_PATTERN, parseMajorInput } from '../../shared/utils/money';
import { formatInstant } from '../../shared/utils/time';
import {
  ApprovalPolicyService,
  Delegation,
  Workflow,
  WorkflowStep,
} from '../procurement/approval-policy.service';
import { OrganizationService, WorkspaceUser } from './organization.service';

/**
 * Approval policies: amount lanes with ordered approver steps, plus bounded
 * delegations. Escalation has no endpoint — the lane threshold
 * (escalateAfterDays) is editable and the scheduler enforces it. Approver
 * pickers list workspace users only for user managers; everyone else types
 * the approver UUID the directory gave them.
 */
@Component({
  selector: 'app-workflows',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatSlideToggleModule,
    MatProgressSpinnerModule,
    LucideAngularModule,
    PageHeaderComponent,
    EmptyStateComponent,
    ErrorStateComponent,
  ],
  templateUrl: './workflows.component.html',
})
export class WorkflowsComponent {
  private readonly policies = inject(ApprovalPolicyService);
  private readonly org = inject(OrganizationService);
  private readonly auth = inject(AuthService);
  private readonly dialogs = inject(MatDialog);
  protected readonly lang = inject(LanguageService);

  protected readonly crumbs = computed(() => [{ label: this.lang.t('admin.policiesCrumb') }]);

  protected readonly icons = { lanes: ScrollText };
  protected readonly formatMinor = formatMinor;
  protected readonly formatInstant = formatInstant;
  protected readonly canApprove = this.auth.hasAuthority('procurement:approve');
  private readonly canSeeUsers = this.auth.hasAuthority('user:manage');

  protected readonly loading = signal(true);
  protected readonly failure = signal<ApiFailure | null>(null);
  protected readonly actionFailure = signal<ApiFailure | null>(null);
  protected readonly lanes = signal<Workflow[]>([]);
  protected readonly steps = signal<WorkflowStep[]>([]);
  protected readonly selectedLane = signal<Workflow | null>(null);
  protected readonly delegations = signal<Delegation[]>([]);
  protected readonly users = signal<WorkspaceUser[]>([]);
  readonly userSearch = new FormControl('', { nonNullable: true });
  readonly userTotal = signal(0);
  private userPage = 0;
  protected readonly notice = signal<{ key: I18nKey; vars: Record<string, string | number> } | null>(
    null,
  );

  protected notify(key: I18nKey, vars: Record<string, string | number> = {}): void {
    this.notice.set({ key, vars });
  }
  protected readonly busy = signal(false);

  readonly laneForm = new FormGroup({
    name: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(200)],
    }),
    minAmount: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(MAJOR_INPUT_PATTERN)],
    }),
    maxAmount: new FormControl('', {
      nonNullable: true,
      validators: [Validators.pattern(MAJOR_INPUT_PATTERN)],
    }),
    escalateAfterDays: new FormControl('3', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^\d+$/)],
    }),
  });
  readonly stepApprover = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required],
  });
  readonly delegateId = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required],
  });
  readonly delegateUntil = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required],
  });

  constructor() {
    this.reload();
    this.userSearch
      .valueChanges.pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => {
        this.userPage = 0;
        this.loadUsers(true);
      });
  }

  private loadUsers(reset: boolean): void {
    if (reset) {
      this.userPage = 0;
    }
    if (!this.canSeeUsers) {
      this.users.set([]);
      this.userTotal.set(0);
      return;
    }
    this.org
      .users(this.userSearch.value, reset ? 0 : this.userPage, 50)
      .subscribe({
        next: (result) => {
          this.users.update((rows) => (reset ? result.rows : [...rows, ...result.rows]));
          this.userTotal.set(result.total);
        },
        error: () => undefined,
      });
  }

  loadMoreUsers(): void {
    this.userPage++;
    this.loadUsers(false);
  }

  reload(): void {
    this.loading.set(true);
    this.failure.set(null);
    this.actionFailure.set(null);
    this.notice.set(null);
    forkJoin({
      lanes: this.policies.workflows(),
      delegations: this.policies.delegations(),
    }).subscribe({
      next: ({ lanes, delegations }) => {
        this.lanes.set(lanes ?? []);
        this.delegations.set(delegations ?? []);
        const selected = this.selectedLane();
        const kept = (lanes ?? []).find((lane) => lane.id === selected?.id) ?? null;
        this.selectedLane.set(kept);
        this.loading.set(false);
        if (kept?.id) {
          this.loadSteps(kept.id);
        } else {
          this.steps.set([]);
        }
      },
      error: (error: unknown) => {
        this.failure.set(parseApiFailure(error));
        this.loading.set(false);
      },
    });
    this.loadUsers(true);
  }

  selectLane(lane: Workflow): void {
    this.selectedLane.set(lane);
    if (lane.id) {
      this.loadSteps(lane.id);
    }
  }

  loadSteps(laneId: string): void {
    this.policies.steps(laneId).subscribe({
      next: (rows) =>
        this.steps.set((rows ?? []).sort((a, b) => (a.stepOrder ?? 0) - (b.stepOrder ?? 0))),
      error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
    });
  }

  createLane(): void {
    if (this.laneForm.invalid || this.busy()) {
      this.laneForm.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.actionFailure.set(null);
    const value = this.laneForm.getRawValue();
    const max = value.maxAmount.trim();
    this.policies
      .createWorkflow({
        name: value.name.trim(),
        minAmountMinor: Math.round((parseMajorInput(value.minAmount) ?? 0) * 100),
        ...(max === '' ? {} : { maxAmountMinor: Math.round((parseMajorInput(max) ?? 0) * 100) }),
        escalateAfterDays: Number.parseInt(value.escalateAfterDays, 10),
      })
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.laneForm.reset({ escalateAfterDays: '3' });
          this.notify('admin.laneCreated');
          this.reload();
        },
        error: (error: unknown) => {
          this.busy.set(false);
          this.actionFailure.set(parseApiFailure(error));
        },
      });
  }

  setLaneActive(lane: Workflow, active: boolean): void {
    if (!lane.id) {
      return;
    }
    this.actionFailure.set(null);
    this.policies.updateWorkflow(lane.id, { active }).subscribe({
      next: () => this.reload(),
      error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
    });
  }

  addStep(): void {
    const lane = this.selectedLane();
    const approverId = this.stepApprover.value.trim();
    if (!lane?.id || !approverId) {
      return;
    }
    const order = this.steps().reduce((max, step) => Math.max(max, step.stepOrder ?? 0), 0) + 1;
    this.actionFailure.set(null);
    this.policies.addStep(lane.id, order, approverId).subscribe({
      next: () => {
        this.stepApprover.reset('');
        this.notify('admin.stepAdded', { n: order });
        this.loadSteps(lane.id as string);
      },
      error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
    });
  }

  removeStep(step: WorkflowStep): void {
    const lane = this.selectedLane();
    if (!lane?.id || !step.id) {
      return;
    }
    const dialog = this.dialogs.open<ConfirmDialogComponent, ConfirmDialogData, boolean>(
      ConfirmDialogComponent,
      {
        width: '420px',
        data: {
          title: this.lang.tx('admin.removeStepTitle', { n: step.stepOrder ?? 0 }),
          message: this.lang.t('admin.removeStepMsg'),
          confirmLabel: this.lang.t('admin.removeStepConfirm'),
        },
      },
    );
    dialog.afterClosed().subscribe((confirmed) => {
      if (confirmed !== true || !lane.id || !step.id) {
        return;
      }
      this.actionFailure.set(null);
      this.policies.removeStep(lane.id, step.id).subscribe({
        next: () => this.loadSteps(lane.id as string),
        error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
      });
    });
  }

  createDelegation(): void {
    const delegateId = this.delegateId.value.trim();
    const until = this.delegateUntil.value;
    if (!delegateId || !until) {
      return;
    }
    const endsAt = new Date(until).toISOString();
    if (Number.isNaN(Date.parse(endsAt))) {
      this.delegateUntil.setErrors({ invalid: true });
      this.delegateUntil.markAsTouched();
      return;
    }
    this.actionFailure.set(null);
    this.policies.delegate(delegateId, endsAt).subscribe({
      next: () => {
        this.delegateId.reset('');
        this.delegateUntil.reset('');
        this.notify('admin.delegationGranted');
        this.reload();
      },
      error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
    });
  }

  revokeDelegation(delegation: Delegation): void {
    if (!delegation.id) {
      return;
    }
    const dialog = this.dialogs.open<ConfirmDialogComponent, ConfirmDialogData, boolean>(
      ConfirmDialogComponent,
      {
        width: '420px',
        data: {
          title: this.lang.t('admin.revokeDelegationTitle'),
          message: this.lang.t('admin.revokeDelegationMsg'),
          confirmLabel: this.lang.t('admin.revokeDelegationConfirm'),
        },
      },
    );
    dialog.afterClosed().subscribe((confirmed) => {
      if (confirmed !== true || !delegation.id) {
        return;
      }
      this.actionFailure.set(null);
      this.policies.revokeDelegation(delegation.id).subscribe({
        next: () => this.reload(),
        error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
      });
    });
  }

  protected resolveUser(userId: string | null | undefined): string {
    if (!userId) {
      return '?';
    }
    return this.users().find((u) => u.id === userId)?.email ?? userId.slice(0, 8);
  }

  protected laneRange(lane: Workflow): string {
    const min = formatMinor(lane.minAmountMinor);
    return lane.maxAmountMinor === null || lane.maxAmountMinor === undefined
      ? this.lang.tx('admin.rangeOpen', { min })
      : this.lang.tx('admin.rangeClosed', { min, max: formatMinor(lane.maxAmountMinor) });
  }

  protected escalatesLabel(days: number | null | undefined): string {
    return this.lang.tx('admin.escalatesAfter', { n: days ?? 3 });
  }

  protected activeLabel(name: string | null | undefined): string {
    return this.lang.tx('admin.activeLane', { name: name ?? '' });
  }

  protected delegationLabel(from: string, to: string, date: string): string {
    return this.lang.tx('admin.delegationLine', { from, to, date });
  }

  protected failureMessage(): string {
    const failure = this.failure();
    return failure ? userMessageFor(failure) : '';
  }

  protected actionFailureMessage(): string {
    const failure = this.actionFailure();
    return failure ? userMessageFor(failure) : '';
  }
}
