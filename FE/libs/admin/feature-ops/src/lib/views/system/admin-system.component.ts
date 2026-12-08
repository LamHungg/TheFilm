import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { AdminOpsService, AuditLogDto, ChangeRequestDto } from '../../services/admin-ops.service';
import { AdminAuthService } from '../../services/admin-auth.service';

@Component({
  selector: 'thefilm-admin-system',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-system.component.html',
  styleUrl: './admin-system.component.scss',
})
export class AdminSystemComponent implements OnInit {
  private readonly adminOps = inject(AdminOpsService);
  private readonly auth = inject(AdminAuthService);
  private readonly cdr = inject(ChangeDetectorRef);

  activeTab: 'approvals' | 'audit' = 'approvals';
  loading = false;
  savingId: number | null = null;
  errorMessage = '';
  successMessage = '';

  changeRequests: ChangeRequestDto[] = [];
  statusFilter: '' | 'PENDING' | 'APPROVED' | 'REJECTED' = 'PENDING';
  selectedRequest: ChangeRequestDto | null = null;
  reviewNote = '';

  auditLogs: AuditLogDto[] = [];
  auditKeyword = '';
  auditObjectType = '';
  selectedAudit: AuditLogDto | null = null;

  get isChainAdmin(): boolean {
    const roles = this.auth.currentUser()?.roles || [];
    return roles.some((r) => ['CHAIN_ADMIN', 'ROLE_CHAIN_ADMIN'].includes(r));
  }

  get pendingCount(): number {
    return this.changeRequests.filter((r) => r.status === 'PENDING').length;
  }

  ngOnInit(): void {
    if (this.isChainAdmin) {
      this.loadChangeRequests();
      this.loadAuditLogs();
    }
  }

  selectTab(tab: 'approvals' | 'audit'): void {
    this.activeTab = tab;
    this.errorMessage = '';
    this.successMessage = '';
    if (tab === 'approvals') this.loadChangeRequests();
    else this.loadAuditLogs();
  }

  loadChangeRequests(): void {
    this.loading = true;
    this.errorMessage = '';
    this.adminOps.getGovernanceChangeRequests(this.statusFilter).subscribe({
      next: (rows) => {
        this.changeRequests = rows;
        if (this.selectedRequest) {
          this.selectedRequest = rows.find((r) => r.changeRequestId === this.selectedRequest?.changeRequestId) || rows[0] || null;
        } else {
          this.selectedRequest = rows[0] || null;
        }
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.errorMessage = err.error?.error?.message || 'Không tải được danh sách yêu cầu chờ duyệt.';
        this.cdr.markForCheck();
      },
    });
  }

  selectRequest(item: ChangeRequestDto): void {
    this.selectedRequest = item;
    this.reviewNote = '';
  }

  approve(item: ChangeRequestDto): void {
    this.savingId = item.changeRequestId;
    this.errorMessage = '';
    this.successMessage = '';
    this.adminOps.approveChangeRequest(item.changeRequestId, this.reviewNote).subscribe({
      next: (updated) => {
        this.savingId = null;
        this.reviewNote = '';
        this.successMessage = `Đã duyệt & áp dụng yêu cầu #${updated.changeRequestId}: ${updated.appliedResult || updated.summary}`;
        this.loadChangeRequests();
        this.loadAuditLogs();
      },
      error: (err: HttpErrorResponse) => {
        this.savingId = null;
        this.errorMessage = err.error?.error?.message || 'Không thể áp dụng yêu cầu này.';
        this.cdr.markForCheck();
      },
    });
  }

  reject(item: ChangeRequestDto): void {
    this.savingId = item.changeRequestId;
    this.errorMessage = '';
    this.successMessage = '';
    this.adminOps.rejectChangeRequest(item.changeRequestId, this.reviewNote).subscribe({
      next: (updated) => {
        this.savingId = null;
        this.reviewNote = '';
        this.successMessage = `Đã từ chối yêu cầu #${updated.changeRequestId}.`;
        this.loadChangeRequests();
        this.loadAuditLogs();
      },
      error: (err: HttpErrorResponse) => {
        this.savingId = null;
        this.errorMessage = err.error?.error?.message || 'Không thể từ chối yêu cầu.';
        this.cdr.markForCheck();
      },
    });
  }

  loadAuditLogs(): void {
    this.loading = true;
    this.errorMessage = '';
    this.adminOps.getGovernanceAuditLogs(this.auditKeyword, '', this.auditObjectType, 120).subscribe({
      next: (rows) => {
        this.auditLogs = rows;
        this.selectedAudit = rows[0] || null;
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.errorMessage = err.error?.error?.message || 'Không tải được nhật ký thao tác nhân viên.';
        this.cdr.markForCheck();
      },
    });
  }

  formatDataEntries(raw: string | null): Array<{ label: string; value: string }> {
    if (!raw || !raw.trim()) return [];
    try {
      const parsed = JSON.parse(raw);
      if (parsed === null || typeof parsed !== 'object') {
        return [{ label: 'Giá trị', value: String(parsed) }];
      }
      if (Array.isArray(parsed)) {
        return parsed.length === 0
          ? []
          : parsed.map((item, idx) => ({
              label: `Mục ${idx + 1}`,
              value: typeof item === 'object' ? JSON.stringify(item) : this.humanizeValue(String(item)),
            }));
      }
      const entries = Object.entries(parsed as Record<string, unknown>);
      return entries.map(([key, val]) => ({
        label: this.fieldLabel(key),
        value: val === null || val === undefined || val === ''
          ? 'Không có'
          : Array.isArray(val)
            ? val.map((v) => this.humanizeValue(String(v))).join(', ')
            : typeof val === 'object'
              ? Object.entries(val as Record<string, unknown>).map(([k, v]) => `${this.fieldLabel(k)}: ${this.humanizeValue(String(v ?? ''))}`).join(' · ')
              : this.humanizeValue(String(val)),
      }));
    } catch {
      return [{ label: 'Nội dung', value: raw }];
    }
  }

  actionLabel(code: string): string {
    return ({
      CHANGE_REQUEST_SUBMITTED: 'Gửi yêu cầu kiểm duyệt',
      CHANGE_REQUEST_APPROVED: 'Duyệt & áp dụng yêu cầu',
      CHANGE_REQUEST_REJECTED: 'Từ chối yêu cầu',
      FNB_PRODUCT_CREATE: 'Thêm sản phẩm F&B',
      FNB_PRODUCT_UPDATE: 'Cập nhật sản phẩm F&B',
      FNB_INVENTORY_RECEIPT: 'Nhập kho F&B',
      FNB_INVENTORY_ISSUE: 'Xuất kho F&B',
      FNB_INVENTORY_WASTE: 'Báo hao hụt kho F&B',
      FNB_INVENTORY_COUNT: 'Kiểm kê kho F&B',
      FNB_INVENTORY_MOVEMENT: 'Điều chỉnh kho F&B',
      DEPARTMENT_PERMISSIONS_UPDATED: 'Cập nhật quyền phòng ban',
      STAFF_ACCOUNT_PROVISIONED: 'Cấp tài khoản nhân viên',
      STAFF_SHIFT_CREATED: 'Xếp ca làm việc',
      STAFF_SHIFT_STATUS_CHANGED: 'Đổi trạng thái ca làm',
      STAFF_ATTENDANCE_REVIEWED: 'Duyệt chấm công',
      STAFF_CLOCK_IN: 'Chấm công vào ca',
      STAFF_CLOCK_OUT_SUBMITTED: 'Chấm công ra ca',
      STAFF_LEAVE_REQUEST_CREATED: 'Tạo đơn nghỉ phép',
      STAFF_LEAVE_REQUEST_REVIEWED: 'Duyệt đơn nghỉ phép',
      EMPLOYEE_CREATED: 'Tạo hồ sơ nhân viên',
      EMPLOYEE_UPDATE: 'Cập nhật hồ sơ nhân viên',
      EMPLOYEE_UPDATED: 'Cập nhật hồ sơ nhân viên',
      EMPLOYEE_STATUS_CHANGED: 'Đổi trạng thái nhân viên',
      EMPLOYEE_ASSIGNMENT_CREATED: 'Tạo phân công nhân sự',
      EMPLOYEE_ASSIGNMENT_UPDATED: 'Cập nhật phân công nhân sự',
      HR_CATALOG_SAVED: 'Lưu danh mục phòng ban / chức vụ',
      SCREENING_CREATE: 'Tạo suất chiếu',
      SCREENING_PUBLISH: 'Công bố suất chiếu',
      ROOM_CREATE: 'Tạo phòng chiếu',
      ROOM_STATUS: 'Đổi trạng thái phòng chiếu',
      LAYOUT_CREATE: 'Tạo sơ đồ ghế',
      LAYOUT_ACTIVATE: 'Kích hoạt sơ đồ ghế',
      LAYOUT_ALIGNMENT_REVISION: 'Căn chỉnh sơ đồ ghế',
      PRICE_RULE_CREATE: 'Tạo quy tắc giá vé',
      PRICE_RULE_UPDATE: 'Cập nhật quy tắc giá vé',
      PRICE_RULE_STATUS: 'Đổi trạng thái giá vé',
      PROMOTION_CREATE: 'Tạo khuyến mãi',
      PROMOTION_UPDATE: 'Cập nhật khuyến mãi',
      PROMOTION_STATUS: 'Đổi trạng thái khuyến mãi',
    } as Record<string, string>)[code] || code.replace(/_/g, ' ');
  }

  objectTypeLabel(type: string): string {
    return ({
      ADMIN_CHANGE_REQUEST: 'Yêu cầu kiểm duyệt',
      FNB_PRODUCT: 'Sản phẩm F&B',
      EMPLOYEE: 'Nhân viên',
      EMPLOYEE_ASSIGNMENT: 'Phân công nhân sự',
      DEPARTMENT: 'Phòng ban',
      SHIFT_ASSIGNMENT: 'Ca làm việc',
      ATTENDANCE_RECORD: 'Chấm công',
      LEAVE_REQUEST: 'Đơn nghỉ phép',
      SCREENING: 'Suất chiếu',
      CINEMA_ROOM: 'Phòng chiếu',
      ROOM_LAYOUT: 'Sơ đồ ghế',
      PRICE_RULE: 'Quy tắc giá vé',
      PROMO_CAMPAIGN: 'Khuyến mãi',
      'job-positions': 'Chức vụ',
      departments: 'Phòng ban',
    } as Record<string, string>)[type] || type.replace(/_/g, ' ');
  }

  private fieldLabel(key: string): string {
    return ({
      status: 'Trạng thái',
      appliedResult: 'Kết quả áp dụng',
      note: 'Ghi chú',
      moduleCode: 'Phân hệ',
      actionCode: 'Loại thao tác',
      summary: 'Nội dung tóm tắt',
      locationId: 'Mã vị trí kho',
      transactionType: 'Loại giao dịch kho',
      quantity: 'Số lượng',
      unitCost: 'Đơn giá nhập',
      reason: 'Lý do',
      productCode: 'Mã sản phẩm',
      productName: 'Tên sản phẩm',
      categoryId: 'Mã danh mục',
      productType: 'Loại sản phẩm',
      unitPrice: 'Giá bán',
      lowStockThreshold: 'Ngưỡng cảnh báo tồn',
      employeeCode: 'Mã nhân viên',
      fullName: 'Họ và tên',
      phone: 'Số điện thoại',
      email: 'Email',
      accountEmail: 'Email đăng nhập',
      roleCode: 'Quyền hệ thống',
      cinemaId: 'Mã rạp',
      departmentId: 'Mã phòng ban',
      jobPositionId: 'Mã chức vụ',
      roomCode: 'Mã phòng',
      roomName: 'Tên phòng',
      hiredOn: 'Ngày vào làm',
      validFrom: 'Hiệu lực từ',
      validTo: 'Hiệu lực đến',
      moduleCodes: 'Danh sách chức năng',
      code: 'Mã',
      name: 'Tên',
      chainId: 'Mã chuỗi',
    } as Record<string, string>)[key] || key;
  }

  private humanizeValue(val: string): string {
    return ({
      PENDING: 'Chờ duyệt',
      APPROVED: 'Đã duyệt',
      REJECTED: 'Đã từ chối',
      ACTIVE: 'Đang hoạt động',
      INACTIVE: 'Ngừng hoạt động',
      RECEIPT: 'Nhập kho',
      ISSUE: 'Xuất kho',
      WASTE: 'Hao hụt',
      COUNT: 'Kiểm kê',
      CHAIN_ADMIN: 'Quản trị chuỗi',
      CINEMA_MANAGER: 'Quản lý rạp',
      HR: 'Nhân sự',
      CASHIER: 'Thu ngân',
      USHER: 'Soát vé',
      FNB: 'F&B & Kho',
      ROOMS: 'Phòng & Ghế',
      STAFF: 'Nhân sự',
    } as Record<string, string>)[val] || val;
  }

  moduleLabel(code: string): string {
    return ({
      FNB: 'F&B & Kho',
      ROOMS: 'Phòng & Ghế',
      STAFF: 'Nhân sự',
    } as Record<string, string>)[code] || code;
  }

  statusLabel(status: string): string {
    return ({
      PENDING: 'Chờ duyệt',
      APPROVED: 'Đã duyệt & áp dụng',
      REJECTED: 'Đã từ chối',
    } as Record<string, string>)[status] || status;
  }
}
