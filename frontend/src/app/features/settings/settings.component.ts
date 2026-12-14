import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { Router, RouterLink } from '@angular/router';
import { LucideAngularModule } from 'lucide-angular';

import { AuthService } from '../../core/auth/auth.service';
import type { I18nKey } from '../../core/i18n/en';
import { LanguageService } from '../../core/i18n/language.service';
import { ErrorStateComponent } from '../../shared/components/error-state/error-state.component';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header.component';
import { Eye, EyeOff } from '../../shared/icons';
import { ApiFailure, parseApiFailure, userMessageFor } from '../../shared/utils/api-errors';

/**
 * Account settings: profile names and self-service password change.
 * Email, roles and status are not editable here by contract design.
 * Unverified mailboxes see a resend banner (resets stay locked until the
 * mailbox is proven). Changing the password ends every session, so success
 * routes to the login screen.
 */
@Component({
  selector: 'app-settings',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterLink,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressSpinnerModule,
    LucideAngularModule,
    PageHeaderComponent,
    ErrorStateComponent,
  ],
  templateUrl: './settings.component.html',
  styleUrl: './settings.component.scss',
})
export class SettingsComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly lang = inject(LanguageService);

  protected readonly icons = { show: Eye, hide: EyeOff };
  protected readonly user = this.auth.currentUser;
  protected readonly crumbs = computed(() => [{ label: this.lang.t('settings.crumb') }]);

  protected readonly canManageUsers =
    this.auth.hasAuthority('user:manage') || this.auth.hasAuthority('tenant:manage');
  protected readonly canManageDepartments =
    this.auth.hasAuthority('department:manage') || this.auth.hasAuthority('tenant:manage');
  protected readonly canManagePolicies =
    this.auth.hasAuthority('procurement:approve') || this.auth.hasAuthority('tenant:manage');
  protected readonly canReadAudit =
    this.auth.hasAuthority('audit:read') || this.auth.hasAuthority('tenant:manage');
  protected readonly canSeeAdmin =
    this.canManageUsers || this.canManageDepartments || this.canManagePolicies || this.canReadAudit;

  protected readonly loading = signal(true);
  protected readonly failure = signal<ApiFailure | null>(null);
  protected readonly actionFailure = signal<ApiFailure | null>(null);
  protected readonly notice = signal<{
    key: I18nKey;
    vars: Record<string, string | number>;
  } | null>(null);

  protected notify(key: I18nKey, vars: Record<string, string | number> = {}): void {
    this.notice.set({ key, vars });
  }
  protected readonly resent = signal(false);
  protected readonly showCurrent = signal(false);
  protected readonly showNew = signal(false);
  protected readonly savingProfile = signal(false);
  protected readonly changingPassword = signal(false);
  protected readonly profileDirty = signal(false);
  protected readonly passwordDirty = signal(false);

  readonly profileForm = new FormGroup({
    firstName: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(100)] }),
    lastName: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(100)] }),
  });
  readonly passwordForm = new FormGroup({
    currentPassword: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    newPassword: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(12), Validators.maxLength(72)],
    }),
    confirmPassword: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });

  constructor() {
    this.reload();
    this.profileForm.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => {
      this.profileDirty.set(true);
    });
    // Clear a stale mismatch as soon as the two fields agree again.
    this.passwordForm.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => {
      this.passwordDirty.set(true);
      const confirm = this.passwordForm.controls.confirmPassword;
      if (
        confirm.hasError('mismatch') &&
        this.passwordForm.controls.newPassword.value === confirm.value
      ) {
        confirm.setErrors(null);
      }
    });
  }

  reload(): void {
    this.loading.set(true);
    this.failure.set(null);
    this.actionFailure.set(null);
    this.auth.refreshProfile().subscribe({
      next: (user) => {
        this.profileForm.setValue({
          firstName: user.firstName ?? '',
          lastName: user.lastName ?? '',
        });
        this.profileForm.markAsPristine();
        this.profileDirty.set(false);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.failure.set(parseApiFailure(error));
        this.loading.set(false);
      },
    });
  }

  saveProfile(): void {
    if (this.profileForm.invalid || this.savingProfile()) {
      this.profileForm.markAllAsTouched();
      return;
    }
    this.savingProfile.set(true);
    this.notice.set(null);
    this.actionFailure.set(null);
    const value = this.profileForm.getRawValue();
    this.auth
      .updateOwnProfile(value.firstName.trim() || null, value.lastName.trim() || null)
      .subscribe({
        next: () => {
          this.savingProfile.set(false);
          this.profileForm.markAsPristine();
          this.profileDirty.set(false);
          this.notify('settings.profileSaved');
        },
        error: (error: unknown) => {
          this.savingProfile.set(false);
          this.actionFailure.set(parseApiFailure(error));
        },
      });
  }

  changePassword(): void {
    if (this.passwordForm.invalid || this.changingPassword()) {
      this.passwordForm.markAllAsTouched();
      return;
    }
    const value = this.passwordForm.getRawValue();
    if (value.newPassword !== value.confirmPassword) {
      this.passwordForm.controls.confirmPassword.setErrors({ mismatch: true });
      return;
    }
    this.changingPassword.set(true);
    this.actionFailure.set(null);
    this.auth.changePassword(value.currentPassword, value.newPassword).subscribe({
      next: () => {
        this.changingPassword.set(false);
        this.passwordForm.markAsPristine();
        this.passwordDirty.set(false);
        this.auth.logout(false);
        void this.router.navigate(['/login']);
      },
      error: (error: unknown) => {
        this.changingPassword.set(false);
        this.actionFailure.set(parseApiFailure(error));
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

  resendVerification(): void {
    const email = this.user()?.email;
    if (!email || this.resent()) {
      return;
    }
    this.auth.resendVerification(email).subscribe({
      next: () => this.resent.set(true),
      error: () => this.resent.set(true),
    });
  }
}
