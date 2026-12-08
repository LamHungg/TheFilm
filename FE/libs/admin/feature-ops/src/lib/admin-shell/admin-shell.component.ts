import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, RouterLink, RouterLinkActive, RouterOutlet, Router } from '@angular/router';
import { AdminAuthService } from '../services/admin-auth.service';
import { AdminOpsService, ChangeRequestDto } from '../services/admin-ops.service';

interface NavItem {
  path: string;
  label: string;
  icon: string;
  moduleCode: string;
}

@Component({
  selector: 'thefilm-admin-shell',
  standalone: true,
  imports: [CommonModule, RouterModule, RouterLink, RouterLinkActive, RouterOutlet],
  templateUrl: './admin-shell.component.html',
  styleUrl: './admin-shell.component.scss',
})
export class AdminShellComponent implements OnInit, OnDestroy {
  readonly auth = inject(AdminAuthService);
  private readonly adminOps = inject(AdminOpsService);
  private readonly router = inject(Router);
  permissionsLoaded = false;
  readonly pendingItems = signal<ChangeRequestDto[]>([]);
  readonly pendingCount = computed(() => this.pendingItems().length);
  readonly myRequests = signal<ChangeRequestDto[]>([]);
  readonly unseenReviewedCount = signal<number>(0);
  readonly isNotifOpen = signal<boolean>(false);
  private pollTimer: ReturnType<typeof setInterval> | null = null;
  private readonly seenStorageKey = 'thefilm.admin.notif.seenAt';
  navItems: NavItem[] = [
    { path: '/admin/overview', label: 'Tổng quan', icon: '⌂', moduleCode: 'OVERVIEW' },
    { path: '/admin/organizations', label: 'Tổ chức & rạp', icon: '◉', moduleCode: 'ORGANIZATIONS' },
    { path: '/admin/movies', label: 'Phim', icon: '▣', moduleCode: 'MOVIES' },
    { path: '/admin/rooms-seats', label: 'Phòng & ghế', icon: '▦', moduleCode: 'ROOMS' },
    { path: '/admin/showtimes', label: 'Lịch chiếu', icon: '▤', moduleCode: 'SHOWTIMES' },
    { path: '/admin/pricing', label: 'Giá & ưu đãi', icon: '₫', moduleCode: 'PRICING' },
    { path: '/admin/vouchers', label: 'Voucher', icon: '◇', moduleCode: 'PRICING' },
    { path: '/admin/ticketing', label: 'Bán vé', icon: '▣', moduleCode: 'TICKETING' },
    { path: '/admin/fnb', label: 'F&B & kho', icon: '◌', moduleCode: 'FNB' },
    { path: '/admin/staff', label: 'Nhân sự', icon: '♙', moduleCode: 'STAFF' },
    { path: '/admin/crm', label: 'CSKH', icon: '✉', moduleCode: 'CRM' },
    { path: '/admin/tax-invoices', label: 'Thuế & hóa đơn', icon: '▤', moduleCode: 'TAX_INVOICES' },
    { path: '/admin/reports', label: 'Báo cáo', icon: '▥', moduleCode: 'REPORTS' },
    { path: '/admin/system', label: 'Kiểm duyệt & HT', icon: '⚙', moduleCode: 'SYSTEM' },
  ];

  get isChainAdmin(): boolean {
    const roles = this.auth.currentUser()?.roles || [];
    return roles.some((role) => ['CHAIN_ADMIN', 'ROLE_CHAIN_ADMIN'].includes(role));
  }

  ngOnInit(): void {
    this.auth.refreshPermissions().subscribe({
      next: (modules) => this.applyPermissions(modules),
      error: () => {
        const roles = this.auth.currentUser()?.roles || [];
        this.applyPermissions(roles.some((role) => ['CHAIN_ADMIN', 'ROLE_CHAIN_ADMIN'].includes(role))
          ? this.navItems.map((item) => item.moduleCode)
          : []);
      },
    });
    this.refreshNotifications();
    this.pollTimer = setInterval(() => this.refreshNotifications(), 20000);
  }

  ngOnDestroy(): void {
    if (this.pollTimer) clearInterval(this.pollTimer);
  }

  refreshNotifications(): void {
    if (this.isChainAdmin) {
      this.adminOps.getGovernanceChangeRequests('PENDING').subscribe({
        next: (rows) => this.pendingItems.set(rows || []),
        error: () => { /* ignore polling error */ },
      });
      return;
    }
    this.adminOps.getMyGovernanceRequests().subscribe({
      next: (rows) => {
        const list = rows || [];
        this.myRequests.set(list);
        const seenAt = typeof localStorage !== 'undefined' ? Number(localStorage.getItem(this.seenStorageKey) || '0') : 0;
        const unseen = list.filter((item) => item.status !== 'PENDING'
          && item.reviewedAt && new Date(item.reviewedAt).getTime() > seenAt).length;
        this.unseenReviewedCount.set(unseen);
      },
      error: () => { /* ignore polling error */ },
    });
  }

  get bellBadgeCount(): number {
    return this.isChainAdmin ? this.pendingCount() : this.unseenReviewedCount();
  }

  toggleNotif(): void {
    const next = !this.isNotifOpen();
    this.isNotifOpen.set(next);
    if (next && !this.isChainAdmin && typeof localStorage !== 'undefined') {
      localStorage.setItem(this.seenStorageKey, String(Date.now()));
      this.unseenReviewedCount.set(0);
    }
  }

  openReviewFromNotif(): void {
    this.isNotifOpen.set(false);
    void this.router.navigateByUrl('/admin/system');
  }

  get visibleNavItems(): NavItem[] {
    return this.navItems.filter((item) => this.auth.currentModules().includes(item.moduleCode));
  }

  private applyPermissions(modules: string[]): void {
    this.auth.currentModules.set(modules);
    this.permissionsLoaded = true;
    const currentPath = this.router.url.split('?')[0];
    const currentItem = this.navItems.find((item) => item.path === currentPath);
    if (currentItem && modules.includes(currentItem.moduleCode)) return;
    const firstAllowed = this.navItems.find((item) => modules.includes(item.moduleCode));
    if (firstAllowed) void this.router.navigateByUrl(firstAllowed.path);
  }

  logout(): void {
    this.auth.logout();
    void this.router.navigate(['/admin/login']);
  }

  get initials(): string {
    const name = this.auth.currentUser()?.displayName || this.auth.currentUser()?.email || 'NV';
    const parts = name.trim().split(/[\s@.]+/).filter(Boolean);
    return parts.length > 1 ? `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase() : name.slice(0, 2).toUpperCase();
  }
}
