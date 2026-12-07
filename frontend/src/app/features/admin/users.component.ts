import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { LucideAngularModule } from 'lucide-angular';
import { debounceTime, distinctUntilChanged } from 'rxjs';

import { AuthService } from '../../core/auth/auth.service';
import type { I18nKey } from '../../core/i18n/en';
import { LanguageService } from '../../core/i18n/language.service';
import {
  ConfirmDialogComponent,
  ConfirmDialogData,
} from '../../shared/components/confirm-dialog/confirm-dialog.component';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header.component';
import { PromptDialogComponent } from '../../shared/components/prompt-dialog/prompt-dialog.component';
import { UsersRound } from '../../shared/icons';
import { ApiFailure, parseApiFailure, userMessageFor } from '../../shared/utils/api-errors';
import {
  Department,
  Membership,
  OrganizationService,
  WorkspaceInvite,
  WorkspaceUser,
} from './organization.service';
/**
 * Users, roles and invites: workspace accounts, live role/status editing,
 * and the invite-only joining flow. The catalog mirrors the backend
 * defaults: TENANT_ADMIN, APPROVER, FINANCE, OFFICER, AUDITOR, MEMBER
 * (unknown names answer 400 UNKNOWN_ROLE). Invite links go out by mail
 * (logged in local mode); the token itself never appears in the UI.
 */
@Component({
  selector: 'app-users',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatPaginatorModule,
    MatSelectModule,
    MatProgressSpinnerModule,
    LucideAngularModule,
    PageHeaderComponent,
    ErrorStateComponent,
  ],
  templateUrl: './users.component.html',
})
export class UsersComponent {
  private readonly org = inject(OrganizationService);
  private readonly auth = inject(AuthService);
  private readonly dialogs = inject(MatDialog);
  protected readonly lang = inject(LanguageService);

  protected readonly icons = { users: UsersRound };
  protected readonly canManageUsers = this.auth.hasAuthority('user:manage');
  protected readonly crumbs = computed(() => [{ label: this.lang.t('nav.users') }]);

  protected readonly loading = signal(true);
  protected readonly failure = signal<ApiFailure | null>(null);
  protected readonly actionFailure = signal<ApiFailure | null>(null);
  protected readonly users = signal<WorkspaceUser[]>([]);
  protected readonly invites = signal<WorkspaceInvite[]>([]);
  protected readonly memberships = signal<Membership[]>([]);
  protected readonly departments = signal<Department[]>([]);
  protected readonly notice = signal<{
    key: I18nKey;
    vars: Record<string, string | number>;
  } | null>(null);

  protected notify(key: I18nKey, vars: Record<string, string | number> = {}): void {
    this.notice.set({ key, vars });
  }
  protected readonly page = signal<PageEvent>({ pageIndex: 0, pageSize: 10, length: 0 });

  readonly newEmail = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.email],
  });
  readonly newPassword = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.minLength(12), Validators.maxLength(72)],
  });
  readonly newRoles = new FormControl<string[]>([], { nonNullable: true });
  readonly roleOptions = ['TENANT_ADMIN', 'APPROVER', 'FINANCE', 'OFFICER', 'AUDITOR', 'MEMBER'];
  readonly searchBox = new FormControl('', { nonNullable: true });
  readonly inviteEmail = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.email],
  });
  readonly inviteRoles = new FormControl<string[]>(['MEMBER'], { nonNullable: true });

  constructor() {
    this.reload();
    this.searchBox.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => {
        this.page.update((p) => ({ ...p, pageIndex: 0 }));
        this.reload();
      });
  }

  reload(): void {
    this.loading.set(true);
    this.failure.set(null);
    this.actionFailure.set(null);
    this.notice.set(null);
    this.loadDepartments();
    const { pageIndex, pageSize } = this.page();
    this.org.users(this.searchBox.value, pageIndex, pageSize).subscribe({
      next: (result) => {
        this.users.set(result.rows);
        this.page.update((p) => ({ ...p, length: result.total }));
        if (this.canManageUsers) {
          this.loadInvites();
        } else {
          this.loading.set(false);
        }
      },
      error: (error: unknown) => {
        this.failure.set(parseApiFailure(error));
        this.loading.set(false);
      },
    });
  }

  onPage(page: PageEvent): void {
    this.page.set(page);
    this.reload();
  }

  /**
   * Department names behind each user. Enrichment only: a failure here
   * clears the map instead of failing the directory.
   */
  private loadDepartments(): void {
    this.org.departments('', 0, 100).subscribe({
      next: (result) => this.departments.set(result.rows),
      error: () => this.departments.set([]),
    });
    this.org.memberships(0, 100).subscribe({
      next: (result) => this.memberships.set(result.rows),
      error: () => this.memberships.set([]),
    });
  }

  protected departmentNames(userId: string | null | undefined): string {
    if (!userId) {
      return '';
    }
    const names = this.memberships()
      .filter((m) => m.userId === userId)
      .map((m) => this.departments().find((d) => d.id === m.departmentId)?.name ?? '')
      .filter((name) => name !== '');
    return [...new Set(names)].join(', ');
  }

  private loadInvites(): void {
    this.org.invites().subscribe({
      next: (rows) => {
        this.invites.set(rows ?? []);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.failure.set(parseApiFailure(error));
        this.loading.set(false);
      },
    });
  }

  createInvite(): void {
    if (this.inviteEmail.invalid || this.inviteRoles.value.length === 0) {
      this.inviteEmail.markAsTouched();
      return;
    }
    this.actionFailure.set(null);
    this.org.invite(this.inviteEmail.value.trim(), this.inviteRoles.value).subscribe({
      next: () => {
        this.inviteEmail.reset('');
        this.inviteRoles.reset(['MEMBER']);
        this.notify('admin.inviteSent');
        this.loadInvites();
      },
      error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
    });
  }

  revokeInvite(invite: WorkspaceInvite): void {
    if (!invite.id) {
      return;
    }
    const dialog = this.dialogs.open<ConfirmDialogComponent, ConfirmDialogData, boolean>(
      ConfirmDialogComponent,
      {
        width: '420px',
        data: {
          title: this.lang.tx('admin.revokeInviteTitle', { email: invite.email ?? '' }),
          message: this.lang.t('admin.revokeInviteMsg'),
          confirmLabel: this.lang.t('admin.revokeInviteConfirm'),
        },
      },
    );
    dialog.afterClosed().subscribe((confirmed) => {
      if (confirmed !== true || !invite.id) {
        return;
      }
      this.actionFailure.set(null);
      this.org.revokeInvite(invite.id).subscribe({
        next: () => {
          this.notify('admin.inviteRevoked');
          this.loadInvites();
        },
        error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
      });
    });
  }

  createUser(): void {
    if (this.newEmail.invalid || this.newPassword.invalid || this.newRoles.value.length === 0) {
      this.newEmail.markAsTouched();
      this.newPassword.markAsTouched();
      return;
    }
    this.actionFailure.set(null);
    this.org
      .createUser({
        email: this.newEmail.value.trim(),
        password: this.newPassword.value,
        roleNames: this.newRoles.value,
      })
      .subscribe({
        next: () => {
          this.newEmail.reset('');
          this.newPassword.reset('');
          this.newRoles.reset([]);
          this.notify('admin.userCreated');
          this.reload();
        },
        error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
      });
  }

  protected roleLabels(roles: string[] | null | undefined): string {
    return (roles ?? []).map((role) => this.lang.roleLabel(role)).join(', ');
  }

  protected failureMessage(): string {
    const failure = this.failure();
    return failure ? userMessageFor(failure) : '';
  }

  protected actionFailureMessage(): string {
    const failure = this.actionFailure();
    return failure ? userMessageFor(failure) : '';
  }

  resetPassword(user: WorkspaceUser): void {
    if (!user.id) {
      return;
    }
    const dialog = this.dialogs.open(PromptDialogComponent, {
      width: '400px',
      data: {
        title: this.lang.tx('admin.resetTitle', { email: user.email ?? 'user' }),
        message: this.lang.t('admin.resetMsg'),
        label: this.lang.t('admin.resetLabel'),
        confirmLabel: this.lang.t('admin.resetConfirm'),
        secret: true,
        minLength: 12,
      },
    });
    dialog.afterClosed().subscribe((password) => {
      if (typeof password === 'string' && password && user.id) {
        this.actionFailure.set(null);
        this.org.resetPassword(user.id, password).subscribe({
          next: () => this.notify('admin.passwordReset', { email: user.email ?? 'user' }),
          error: (error: unknown) => this.actionFailure.set(parseApiFailure(error)),
        });
      }
    });
  }
}
