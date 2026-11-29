import { Routes } from '@angular/router';

import { adminGuard } from '../../core/guards/admin.guard';

/** Workspace administration: settings, departments, users, lanes, audit. */
export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./workspace.component').then((m) => m.WorkspaceComponent),
    canActivate: [adminGuard],
    data: {
      breadcrumbKey: 'nav.adminWorkspace',
      authorities: ['tenant:manage', 'department:manage', 'user:manage'],
    },
  },
  {
    path: 'departments',
    loadComponent: () => import('./departments.component').then((m) => m.DepartmentsComponent),
    canActivate: [adminGuard],
    data: {
      breadcrumbKey: 'nav.departments',
      authorities: ['department:manage', 'tenant:manage'],
    },
  },
  {
    path: 'users',
    loadComponent: () => import('./users.component').then((m) => m.UsersComponent),
    canActivate: [adminGuard],
    data: { breadcrumbKey: 'nav.users', authorities: ['user:manage', 'tenant:manage'] },
  },
  {
    path: 'workflows',
    loadComponent: () => import('./workflows.component').then((m) => m.WorkflowsComponent),
    canActivate: [adminGuard],
    data: {
      breadcrumbKey: 'admin.policiesCrumb',
      authorities: ['procurement:approve', 'tenant:manage'],
    },
  },
  {
    path: 'audit',
    loadComponent: () =>
      import('./audit-trail/audit-trail.component').then((m) => m.AuditTrailComponent),
    canActivate: [adminGuard],
    data: { breadcrumbKey: 'admin.trailTitle', authorities: ['audit:read', 'tenant:manage'] },
  },
];
