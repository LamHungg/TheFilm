import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import {
  AdminOpsService,
  EmployeeDto,
  EmployeeCreateRequest,
  EmployeeStatusCode,
  ChainDto,
  CinemaAdminDto,
  HrCatalogItem,
  DepartmentModulePermission,
  StaffShiftDto,
  StaffAttendanceDto,
  StaffLeaveDto,
  StaffLeaveTypeDto,
  EmployeeAssignmentDto,
} from '../../services/admin-ops.service';
import { AdminAuthService } from '../../services/admin-auth.service';

@Component({
  selector: 'thefilm-admin-staff',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-staff.component.html',
  styleUrl: './admin-staff.component.scss',
})
export class AdminStaffComponent implements OnInit {
  private readonly adminOps = inject(AdminOpsService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly adminAuth = inject(AdminAuthService);

  loading = false;
  staffList: EmployeeDto[] = [];
  employeeOptions: EmployeeDto[] = [];
  chains: ChainDto[] = [];
  cinemas: CinemaAdminDto[] = [];
  departments: HrCatalogItem[] = [];
  jobPositions: HrCatalogItem[] = [];
  catalogDepartments: HrCatalogItem[] = [];
  catalogJobPositions: HrCatalogItem[] = [];
  lookupsError = '';
  selectedStaff: EmployeeDto | null = null;
  isStatusModalOpen = false;
  isStatusSaving = false;
  statusError = '';
  statusReason = '';
  nextEmployeeStatus: EmployeeStatusCode = 'ACTIVE';
  statusSuccess = '';
  isPermissionModalOpen = false;
  isPermissionLoading = false;
  isPermissionSaving = false;
  permissionError = '';
  permissionSuccess = '';
  permissionDepartments: HrCatalogItem[] = [];
  permissionChainId: number | null = null;
  selectedPermissionDepartmentId: number | null = null;
  departmentPermissions: DepartmentModulePermission[] = [];
  activeTab = 0;
  staffKeyword = '';
  staffStatusFilter = '';
  staffPage = 0;
  staffPageSize = 20;
  staffTotalPages = 0;
  staffTotalItems = 0;
  selectedCinemaId: number | null = null;
  scheduleFrom = this.monthStartDate();
  scheduleTo = this.monthEndDate();
  shiftRows: StaffShiftDto[] = [];
  attendanceRows: StaffAttendanceDto[] = [];
  leaveRows: StaffLeaveDto[] = [];
  leaveTypes: StaffLeaveTypeDto[] = [];
  operationsLoading = false;
  operationsSaving = false;
  operationsError = '';
  operationsSuccess = '';
  attendanceReviewReason = '';
  shiftForm = { employeeId: 0, startsAt: '', endsAt: '', dutyCode: 'CASHIER' };
  shiftBoardWeekStart = this.mondayOf(this.businessDate());
  draggedEmployee: EmployeeDto | null = null;
  selectedBoardEmployeeId: number | null = null;
  dragOverCellKey: string | null = null;
  showCustomShiftForm = false;
  readonly shiftSlots: ReadonlyArray<{
    key: 'MORNING' | 'AFTERNOON' | 'EVENING' | 'NIGHT';
    label: string;
    timeRange: string;
    startHour: number;
    startMinute: number;
    endHour: number;
    endMinute: number;
    overnight?: boolean;
  }> = [
    { key: 'MORNING', label: 'Ca Sáng', timeRange: '08:00 – 12:30', startHour: 8, startMinute: 0, endHour: 12, endMinute: 30 },
    { key: 'AFTERNOON', label: 'Ca Chiều', timeRange: '12:30 – 17:30', startHour: 12, startMinute: 30, endHour: 17, endMinute: 30 },
    { key: 'EVENING', label: 'Ca Tối', timeRange: '17:30 – 22:30', startHour: 17, startMinute: 30, endHour: 22, endMinute: 30 },
    { key: 'NIGHT', label: 'Ca Đêm', timeRange: '22:00 – 01:00', startHour: 22, startMinute: 0, endHour: 1, endMinute: 0, overnight: true },
  ];
  leaveForm = { employeeId: 0, leaveTypeId: 0, startsAt: '', endsAt: '', reason: '' };
  editStaffForm: (Omit<EmployeeCreateRequest, 'cinemaId' | 'departmentId' | 'jobPositionId'> & {
    cinemaId: number | null;
    departmentId: number | null;
    jobPositionId: number | null;
  }) | null = null;
  isEditStaffOpen = false;
  editStaffError = '';
  isProvisionAccountOpen = false;
  provisionSaving = false;
  provisionError = '';
  provisionForm = { accountEmail: '', initialPassword: '', roleCode: 'CASHIER' };
  selectedStaffAssignment: EmployeeAssignmentDto | null = null;
  editDepartments: HrCatalogItem[] = [];
  editJobPositions: HrCatalogItem[] = [];

  tabs = [
    { label: 'Hồ sơ nhân sự (Live API)', active: true },
    { label: 'Phân ca làm việc', active: false },
    { label: 'Chấm công & Điểm danh', active: false },
    { label: 'Quản lý nghỉ phép', active: false },
  ];

  // Modal Create
  isModalOpen = false;
  isSaving = false;
  saveError = '';
  saveSuccess = '';
  isCatalogModalOpen = false;
  isCatalogSaving = false;
  catalogError = '';
  newCatalog: { kind: 'departments' | 'job-positions'; code: string; name: string } = {
    kind: 'departments', code: '', name: '',
  };
  editingCatalogId: number | null = null;
  catalogStatus: 'ACTIVE' | 'INACTIVE' = 'ACTIVE';

  newStaff: {
    chainId: number;
    employeeCode: string;
    fullName: string;
    dateOfBirth: string;
    phone: string;
    email: string;
    hiredOn: string;
    accountMode: 'NONE' | 'CREATE';
    accountEmail: string;
    initialPassword: string;
    roleCode: string;
    cinemaId: number | null;
    departmentId: number | null;
    jobPositionId: number | null;
  } = {
    chainId: 0,
    employeeCode: '',
    fullName: '',
    dateOfBirth: '',
    phone: '',
    email: '',
    hiredOn: new Date().toISOString().substring(0, 10),
    accountMode: 'NONE',
    accountEmail: '',
    initialPassword: '',
    roleCode: '',
    cinemaId: null,
    departmentId: null,
    jobPositionId: null,
  };

  ngOnInit(): void {
    this.loadStaff();
    this.loadEmployeeOptions();
    this.loadAssignmentLookups();
  }

  private loadEmployeeOptions(): void {
    this.adminOps.getEmployeePage(0, 100, '', 'ACTIVE').subscribe({
      next: (page) => {
        this.employeeOptions = page?.items || [];
        this.cdr.markForCheck();
      },
    });
  }

  get activeCinemas(): CinemaAdminDto[] {
    return this.cinemas.filter((cinema) => cinema.chainId === Number(this.newStaff.chainId) && cinema.status === 'ACTIVE');
  }

  get canManageEmployeeStatus(): boolean {
    const roles = this.adminAuth.currentUser()?.roles || [];
    return roles.some((role) => ['CHAIN_ADMIN', 'ROLE_CHAIN_ADMIN', 'HR', 'ROLE_HR'].includes(role));
  }

  get canManageDepartmentPermissions(): boolean {
    const roles = this.adminAuth.currentUser()?.roles || [];
    return roles.some((role) => ['CHAIN_ADMIN', 'ROLE_CHAIN_ADMIN'].includes(role));
  }

  openPermissionModal(): void {
    this.permissionError = '';
    this.permissionSuccess = '';
    this.isPermissionModalOpen = true;
    this.permissionChainId = this.selectedStaff?.chainId || this.newStaff.chainId || this.chains[0]?.chainId || null;
    this.loadPermissionDepartments();
  }

  loadPermissionDepartments(): void {
    if (!this.permissionChainId) {
      this.permissionDepartments = [];
      this.selectedPermissionDepartmentId = null;
      this.departmentPermissions = [];
      this.permissionError = 'Tạo chuỗi trước khi cấu hình quyền phòng ban.';
      return;
    }
    this.isPermissionLoading = true;
    this.permissionError = '';
    this.adminOps.getHrCatalog('departments', this.permissionChainId).subscribe({
      next: (departments) => {
        this.permissionDepartments = departments.filter((department) => department.status === 'ACTIVE');
        if (!this.permissionDepartments.some((department) => department.id === this.selectedPermissionDepartmentId)) {
          this.selectedPermissionDepartmentId = this.permissionDepartments[0]?.id || null;
        }
        if (this.selectedPermissionDepartmentId) this.loadDepartmentPermissions();
        else {
          this.departmentPermissions = [];
          this.isPermissionLoading = false;
          this.permissionError = 'Phòng ban này chưa có danh mục đang hoạt động.';
          this.cdr.markForCheck();
        }
      },
      error: (error: HttpErrorResponse) => {
        this.isPermissionLoading = false;
        this.permissionError = error.error?.error?.message || 'Không tải được phòng ban của chuỗi.';
        this.cdr.markForCheck();
      },
    });
  }

  closePermissionModal(): void {
    if (!this.isPermissionSaving) this.isPermissionModalOpen = false;
  }

  loadDepartmentPermissions(): void {
    const departmentId = this.selectedPermissionDepartmentId;
    if (!departmentId) {
      this.departmentPermissions = [];
      return;
    }
    this.isPermissionLoading = true;
    this.permissionError = '';
    this.adminOps.getDepartmentPermissions(departmentId).subscribe({
      next: (permissions) => {
        this.departmentPermissions = permissions;
        this.isPermissionLoading = false;
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        this.permissionError = error.error?.error?.message || 'Không tải được quyền của phòng ban.';
        this.isPermissionLoading = false;
        this.cdr.markForCheck();
      },
    });
  }

  saveDepartmentPermissions(): void {
    const departmentId = this.selectedPermissionDepartmentId;
    if (!departmentId) return;
    const moduleCodes = this.departmentPermissions.filter((permission) => permission.enabled)
      .map((permission) => permission.moduleCode);
    this.isPermissionSaving = true;
    this.permissionError = '';
    this.adminOps.saveDepartmentPermissions(departmentId, moduleCodes).subscribe({
      next: () => {
        const department = this.permissionDepartments.find((item) => item.id === departmentId);
        this.permissionSuccess = `Đã lưu ${moduleCodes.length} nhóm chức năng cho phòng ban ${department?.name || ''}.`;
        this.isPermissionSaving = false;
        this.isPermissionModalOpen = false;
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        this.permissionError = error.error?.error?.message || 'Không lưu được quyền phòng ban.';
        this.isPermissionSaving = false;
        this.cdr.markForCheck();
      },
    });
  }

  private loadAssignmentLookups(): void {
    this.lookupsError = '';
    this.adminOps.getChains().subscribe({
      next: (items) => {
        this.chains = items.filter((item) => item.status === 'ACTIVE');
        if (!this.chains.some((item) => item.chainId === Number(this.newStaff.chainId))) {
          this.newStaff.chainId = this.chains[0]?.chainId || 0;
        }
        this.adminOps.getCinemas().subscribe({
          next: (cinemas) => {
            this.cinemas = cinemas;
            this.selectedCinemaId = cinemas.find((item) => item.status === 'ACTIVE')?.cinemaId || null;
            this.loadChainCatalogs();
            if (this.selectedCinemaId) this.loadStaffOperations();
            this.cdr.markForCheck();
          },
          error: () => { this.lookupsError = 'Không tải được danh sách rạp.'; this.cdr.markForCheck(); },
        });
        this.cdr.markForCheck();
      },
      error: () => { this.lookupsError = 'Không tải được danh sách chuỗi rạp.'; this.cdr.markForCheck(); },
    });
  }

  onChainChanged(): void {
    this.newStaff.cinemaId = null;
    this.newStaff.departmentId = null;
    this.newStaff.jobPositionId = null;
    this.loadChainCatalogs();
  }

  private loadChainCatalogs(): void {
    const chainId = Number(this.newStaff.chainId);
    if (!chainId) {
      this.departments = [];
      this.jobPositions = [];
      return;
    }
    this.adminOps.getHrCatalog('departments', chainId).subscribe({
      next: (items) => {
        this.catalogDepartments = items;
        this.departments = items.filter((item) => item.status === 'ACTIVE');
        this.cdr.markForCheck();
      },
      error: () => { this.lookupsError = 'Không tải được danh mục phòng ban.'; this.cdr.markForCheck(); },
    });
    this.adminOps.getHrCatalog('job-positions', chainId).subscribe({
      next: (items) => {
        this.catalogJobPositions = items;
        this.jobPositions = items.filter((item) => item.status === 'ACTIVE');
        this.cdr.markForCheck();
      },
      error: () => { this.lookupsError = 'Không tải được danh mục chức vụ.'; this.cdr.markForCheck(); },
    });
  }

  loadStaff(): void {
    this.loading = true;
    this.adminOps.getEmployeePage(this.staffPage, this.staffPageSize, this.staffKeyword, this.staffStatusFilter).subscribe({
      next: (page) => {
        this.staffList = page?.items || [];
        this.staffTotalPages = page?.totalPages || 0;
        this.staffTotalItems = page?.totalItems || 0;
        this.selectedStaff = this.staffList.find((item) => item.employeeId === this.selectedStaff?.employeeId)
          || this.staffList[0] || null;
        if (this.selectedStaff) {
          this.loadSelectedStaffAssignment(this.selectedStaff.employeeId, this.selectedStaff.chainId);
        } else {
          this.selectedStaffAssignment = null;
        }
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        this.staffList = [];
        this.loading = false;
        this.operationsError = error.error?.error?.message || 'Không tải được danh sách nhân sự.';
        this.cdr.markForCheck();
      },
    });
  }

  selectStaff(staff: EmployeeDto): void {
    this.selectedStaff = staff;
    this.statusSuccess = '';
    this.loadSelectedStaffAssignment(staff.employeeId, staff.chainId);
  }

  private loadSelectedStaffAssignment(employeeId: number, chainId: number): void {
    this.selectedStaffAssignment = null;
    this.loadEditCatalogs(chainId);
    this.adminOps.getEmployeeAssignments(employeeId).subscribe({
      next: (assignments) => {
        if (this.selectedStaff?.employeeId !== employeeId) return;
        this.selectedStaffAssignment = this.pickCurrentAssignment(assignments);
        this.cdr.markForCheck();
      },
      error: () => {
        if (this.selectedStaff?.employeeId !== employeeId) return;
        this.selectedStaffAssignment = null;
        this.cdr.markForCheck();
      },
    });
  }

  private pickCurrentAssignment(assignments: EmployeeAssignmentDto[]): EmployeeAssignmentDto | null {
    const today = this.businessDate();
    return assignments.find((assignment) => assignment.status === 'ACTIVE'
      && assignment.validFrom <= today && (!assignment.validTo || assignment.validTo > today))
      || assignments[0] || null;
  }

  private loadEditCatalogs(chainId: number): void {
    if (!chainId) {
      this.editDepartments = [];
      this.editJobPositions = [];
      return;
    }
    this.adminOps.getHrCatalog('departments', chainId).subscribe({
      next: (items) => {
        this.editDepartments = items.filter((item) => item.status === 'ACTIVE');
        this.cdr.markForCheck();
      },
    });
    this.adminOps.getHrCatalog('job-positions', chainId).subscribe({
      next: (items) => {
        this.editJobPositions = items.filter((item) => item.status === 'ACTIVE');
        this.cdr.markForCheck();
      },
    });
  }

  get editStaffCinemas(): CinemaAdminDto[] {
    const chainId = Number(this.editStaffForm?.chainId || 0);
    return this.cinemas.filter((cinema) => cinema.status === 'ACTIVE' && (!chainId || cinema.chainId === chainId));
  }

  get selectedStaffCinemaName(): string {
    const cinemaId = this.selectedStaffAssignment?.cinemaId;
    if (!cinemaId) return 'Chưa phân công';
    return this.cinemas.find((c) => c.cinemaId === cinemaId)?.cinemaName || `Rạp #${cinemaId}`;
  }

  get selectedStaffDepartmentName(): string {
    const departmentId = this.selectedStaffAssignment?.departmentId;
    if (!departmentId) return 'Chưa phân công';
    return this.editDepartments.find((d) => d.id === departmentId)?.name
      || this.catalogDepartments.find((d) => d.id === departmentId)?.name
      || `Phòng ban #${departmentId}`;
  }

  get selectedStaffJobPositionName(): string {
    const jobPositionId = this.selectedStaffAssignment?.jobPositionId;
    if (!jobPositionId) return 'Chưa có chức vụ';
    return this.editJobPositions.find((p) => p.id === jobPositionId)?.name
      || this.catalogJobPositions.find((p) => p.id === jobPositionId)?.name
      || `Chức vụ #${jobPositionId}`;
  }

  employeeStatusLabel(status: string): string {
    return ({
      PENDING: 'Chờ xác nhận',
      ACTIVE: 'Đang làm việc',
      ON_LEAVE: 'Đang nghỉ phép',
      TERMINATED: 'Đã chấm dứt làm việc',
    } as Record<string, string>)[status] || status;
  }

  openStatusModal(): void {
    if (!this.selectedStaff) return;
    this.statusError = '';
    this.statusReason = '';
    this.nextEmployeeStatus = this.selectedStaff.status === 'ACTIVE' ? 'ON_LEAVE' : 'ACTIVE';
    this.isStatusModalOpen = true;
  }

  closeStatusModal(): void {
    if (!this.isStatusSaving) this.isStatusModalOpen = false;
  }

  submitEmployeeStatus(): void {
    const employee = this.selectedStaff;
    const reason = this.statusReason.trim();
    if (!employee || !reason) {
      this.statusError = 'Nhập lý do đổi trạng thái để lưu vào nhật ký nhân sự.';
      return;
    }
    this.isStatusSaving = true;
    this.statusError = '';
    this.adminOps.updateEmployeeStatus(employee.employeeId, this.nextEmployeeStatus, reason).subscribe({
      next: (updated) => {
        this.staffList = this.staffList.map((item) => item.employeeId === updated.employeeId ? updated : item);
        this.selectedStaff = updated;
        this.statusSuccess = `Đã cập nhật trạng thái ${updated.fullName}: ${this.employeeStatusLabel(updated.status)}.`;
        this.isStatusSaving = false;
        this.isStatusModalOpen = false;
        this.loadEmployeeOptions();
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        this.statusError = error.error?.error?.message || 'Không đổi được trạng thái. Chỉ quản trị chuỗi hoặc HR được thực hiện.';
        this.isStatusSaving = false;
        this.cdr.markForCheck();
      },
    });
  }

  selectTab(index: number): void {
    this.activeTab = index;
    this.tabs.forEach((t, i) => (t.active = i === index));
    this.operationsError = '';
    this.operationsSuccess = '';
    if (index === 1 || index === 3) this.loadEmployeeOptions();
    if (index > 0) this.loadStaffOperations();
  }

  submitStaffSearch(): void { this.staffPage = 0; this.loadStaff(); }
  changeStaffPage(delta: number): void {
    const next = this.staffPage + delta;
    if (next < 0 || next >= this.staffTotalPages) return;
    this.staffPage = next;
    this.loadStaff();
  }

  private monthStartDate(): string {
    const today = this.businessDate();
    return `${today.slice(0, 7)}-01`;
  }

  private monthEndDate(): string {
    const [year, month] = this.businessDate().split('-').map(Number);
    const lastDay = new Date(Date.UTC(year, month, 0)).getUTCDate();
    return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(lastDay).padStart(2, '0')}`;
  }

  private businessDate(addDays = 0): string {
    const parts = new Intl.DateTimeFormat('en-CA', {
      timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit',
    }).formatToParts(new Date()).reduce((acc, part) => ({ ...acc, [part.type]: part.value }), {} as Record<string, string>);
    const date = new Date(`${parts['year']}-${parts['month']}-${parts['day']}T00:00:00+07:00`);
    date.setUTCDate(date.getUTCDate() + addDays);
    return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).format(date);
  }

  private rangeDateTime(day: string, end = false): string {
    return `${day}T${end ? '23:59:59' : '00:00:00'}+07:00`;
  }

  private sanitizeApiError(message: string | undefined, fallback: string): string {
    if (!message) return fallback;
    if (/java\.lang\.|Failed to convert value of type|Method parameter '/i.test(message)) {
      return fallback;
    }
    return message;
  }

  private operationFailed(error: HttpErrorResponse, fallback: string): void {
    this.operationsError = this.sanitizeApiError(error.error?.error?.message, fallback);
    this.operationsLoading = false;
    this.operationsSaving = false;
    this.cdr.markForCheck();
  }

  loadStaffOperations(): void {
    if (!this.selectedCinemaId || this.activeTab === 0) return;
    this.operationsLoading = true;
    this.operationsError = '';
    const from = this.rangeDateTime(this.scheduleFrom);
    const to = this.rangeDateTime(this.scheduleTo, true);
    if (this.activeTab === 1) {
      this.adminOps.getStaffShifts(this.selectedCinemaId, from, to).subscribe({
        next: (rows) => { this.shiftRows = rows; this.operationsLoading = false; this.cdr.markForCheck(); },
        error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không tải được lịch phân ca.'),
      });
    } else if (this.activeTab === 2) {
      this.adminOps.getStaffAttendance(this.selectedCinemaId, from, to).subscribe({
        next: (rows) => { this.attendanceRows = rows; this.operationsLoading = false; this.cdr.markForCheck(); },
        error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không tải được dữ liệu chấm công.'),
      });
    } else {
      this.adminOps.getStaffLeaveTypes().subscribe({
        next: (types) => {
          this.leaveTypes = types;
          this.adminOps.getStaffLeaveRequests(this.selectedCinemaId as number).subscribe({
            next: (rows) => { this.leaveRows = rows; this.operationsLoading = false; this.cdr.markForCheck(); },
            error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không tải được đơn nghỉ phép.'),
          });
        },
        error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không tải được danh mục loại nghỉ.'),
      });
    }
  }

  private mondayOf(isoDay: string): string {
    const [y, m, d] = isoDay.split('-').map(Number);
    const date = new Date(Date.UTC(y, m - 1, d));
    const dayOfWeek = date.getUTCDay(); // 0=Sun..6=Sat
    const diffToMonday = dayOfWeek === 0 ? -6 : 1 - dayOfWeek;
    date.setUTCDate(date.getUTCDate() + diffToMonday);
    return date.toISOString().slice(0, 10);
  }

  private addDaysIso(isoDay: string, days: number): string {
    const [y, m, d] = isoDay.split('-').map(Number);
    const date = new Date(Date.UTC(y, m - 1, d + days));
    return date.toISOString().slice(0, 10);
  }

  get weekDays(): Array<{ iso: string; dayLabel: string; dateLabel: string; isToday: boolean }> {
    const labels = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'];
    const today = this.businessDate();
    return labels.map((dayLabel, idx) => {
      const iso = this.addDaysIso(this.shiftBoardWeekStart, idx);
      const [, month, day] = iso.split('-');
      return { iso, dayLabel, dateLabel: `${day}/${month}`, isToday: iso === today };
    });
  }

  get weekRangeLabel(): string {
    const days = this.weekDays;
    return `${days[0].dateLabel} – ${days[6].dateLabel}/${days[6].iso.slice(0, 4)}`;
  }

  shiftWeek(deltaWeeks: number): void {
    this.shiftBoardWeekStart = this.addDaysIso(this.shiftBoardWeekStart, deltaWeeks * 7);
    const weekEnd = this.addDaysIso(this.shiftBoardWeekStart, 6);
    if (this.shiftBoardWeekStart < this.scheduleFrom) this.scheduleFrom = this.shiftBoardWeekStart;
    if (weekEnd > this.scheduleTo) this.scheduleTo = weekEnd;
    this.loadStaffOperations();
  }

  goToCurrentWeek(): void {
    this.shiftBoardWeekStart = this.mondayOf(this.businessDate());
    this.loadStaffOperations();
  }

  onEmployeeDragStart(staff: EmployeeDto, event: DragEvent): void {
    this.draggedEmployee = staff;
    this.selectedBoardEmployeeId = staff.employeeId;
    if (event.dataTransfer) {
      event.dataTransfer.effectAllowed = 'copy';
      event.dataTransfer.setData('text/plain', String(staff.employeeId));
    }
  }

  onEmployeeDragEnd(): void {
    this.draggedEmployee = null;
    this.dragOverCellKey = null;
  }

  toggleBoardEmployee(staff: EmployeeDto): void {
    this.selectedBoardEmployeeId = this.selectedBoardEmployeeId === staff.employeeId ? null : staff.employeeId;
  }

  onCellDragOver(event: DragEvent, slotKey: string, dayIso: string): void {
    event.preventDefault();
    if (event.dataTransfer) event.dataTransfer.dropEffect = 'copy';
    this.dragOverCellKey = `${slotKey}_${dayIso}`;
  }

  onCellDragLeave(slotKey: string, dayIso: string): void {
    if (this.dragOverCellKey === `${slotKey}_${dayIso}`) {
      this.dragOverCellKey = null;
    }
  }

  onCellDrop(event: DragEvent, slot: (typeof this.shiftSlots)[number], dayIso: string): void {
    event.preventDefault();
    this.dragOverCellKey = null;
    const rawId = event.dataTransfer?.getData('text/plain');
    const empId = this.draggedEmployee?.employeeId || (rawId ? Number(rawId) : null) || this.selectedBoardEmployeeId;
    this.draggedEmployee = null;
    if (!empId) return;
    this.assignEmployeeToSlot(empId, slot, dayIso);
  }

  onCellQuickAssign(slot: (typeof this.shiftSlots)[number], dayIso: string): void {
    if (!this.selectedBoardEmployeeId || this.operationsSaving) return;
    this.assignEmployeeToSlot(this.selectedBoardEmployeeId, slot, dayIso);
  }

  private assignEmployeeToSlot(employeeId: number, slot: (typeof this.shiftSlots)[number], dayIso: string): void {
    if (!this.selectedCinemaId) {
      this.operationsError = 'Vui lòng chọn rạp trước khi xếp ca.';
      return;
    }
    const pad = (n: number) => String(n).padStart(2, '0');
    const startLocal = `${dayIso}T${pad(slot.startHour)}:${pad(slot.startMinute)}:00+07:00`;
    const endDay = slot.overnight ? this.addDaysIso(dayIso, 1) : dayIso;
    const endLocal = `${endDay}T${pad(slot.endHour)}:${pad(slot.endMinute)}:00+07:00`;
    this.createShiftWithRange(
      employeeId,
      new Date(startLocal).toISOString(),
      new Date(endLocal).toISOString(),
      this.shiftForm.dutyCode,
    );
  }

  shiftsForCell(slotKey: string, dayIso: string): StaffShiftDto[] {
    return this.shiftRows.filter((shift) => {
      const parts = new Intl.DateTimeFormat('en-CA', {
        timeZone: 'Asia/Ho_Chi_Minh',
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        hour12: false,
      }).formatToParts(new Date(shift.startsAt)).reduce((acc, part) => ({ ...acc, [part.type]: part.value }), {} as Record<string, string>);
      const shiftDay = `${parts['year']}-${parts['month']}-${parts['day']}`;
      if (shiftDay !== dayIso) return false;
      const hour = Number(parts['hour']) % 24;
      const matchedSlot = hour >= 6 && hour < 12 ? 'MORNING'
        : hour >= 12 && hour < 17 ? 'AFTERNOON'
        : hour >= 17 && hour < 22 ? 'EVENING'
        : 'NIGHT';
      return matchedSlot === slotKey;
    });
  }

  saveShift(): void {
    if (!this.selectedCinemaId) {
      this.operationsError = 'Vui lòng chọn rạp trước khi xếp ca.';
      return;
    }
    if (!this.shiftForm.employeeId || !this.shiftForm.startsAt || !this.shiftForm.endsAt) {
      this.operationsError = 'Vui lòng chọn nhân viên, thời gian bắt đầu và kết thúc ca.';
      return;
    }
    if (new Date(this.shiftForm.endsAt) <= new Date(this.shiftForm.startsAt)) {
      this.operationsError = 'Thời gian kết thúc ca phải sau thời gian bắt đầu.';
      return;
    }
    this.createShiftWithRange(
      this.shiftForm.employeeId,
      new Date(this.shiftForm.startsAt).toISOString(),
      new Date(this.shiftForm.endsAt).toISOString(),
      this.shiftForm.dutyCode,
    );
  }

  private createShiftWithRange(employeeId: number, startsAt: string, endsAt: string, dutyCode: string): void {
    if (!this.selectedCinemaId) return;
    this.operationsSaving = true;
    this.operationsError = '';
    this.adminOps.createStaffShift({
      employeeId,
      cinemaId: this.selectedCinemaId,
      startsAt,
      endsAt,
      dutyCode: dutyCode.trim() || undefined,
    }).subscribe({
      next: () => {
        this.operationsSaving = false;
        this.operationsSuccess = 'Đã xếp ca làm việc thành công.';
        this.loadStaffOperations();
      },
      error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không tạo được ca làm việc.'),
    });
  }

  setShiftStatus(shift: StaffShiftDto, status: StaffShiftDto['status']): void {
    if (!this.selectedCinemaId) return;
    this.operationsSaving = true; this.operationsError = '';
    this.adminOps.updateStaffShiftStatus(shift.shiftAssignmentId, this.selectedCinemaId, status).subscribe({
      next: () => { this.operationsSaving = false; this.operationsSuccess = 'Đã cập nhật trạng thái ca.'; this.loadStaffOperations(); },
      error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không cập nhật được trạng thái ca.'),
    });
  }

  clockAttendance(row: StaffAttendanceDto, action: 'clock-in' | 'clock-out'): void {
    if (!this.selectedCinemaId) return;
    this.operationsSaving = true; this.operationsError = '';
    this.adminOps.clockStaff(row.shiftAssignmentId, this.selectedCinemaId, action, action === 'clock-in' ? 'Ghi nhận vào ca' : 'Gửi giờ ra').subscribe({
      next: () => { this.operationsSaving = false; this.operationsSuccess = 'Đã ghi nhận chấm công.'; this.loadStaffOperations(); },
      error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không ghi nhận được chấm công.'),
    });
  }

  reviewAttendance(row: StaffAttendanceDto, status: 'APPROVED' | 'REJECTED'): void {
    if (!this.selectedCinemaId) return;
    const reason = this.attendanceReviewReason.trim();
    if (!reason) { this.operationsError = 'Nhập lý do duyệt hoặc từ chối chấm công.'; return; }
    this.operationsSaving = true; this.operationsError = '';
    this.adminOps.reviewStaffAttendance(row.shiftAssignmentId, this.selectedCinemaId, status, reason).subscribe({
      next: () => { this.attendanceReviewReason = ''; this.operationsSaving = false; this.operationsSuccess = 'Đã xử lý bản ghi chấm công.'; this.loadStaffOperations(); },
      error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không xử lý được bản ghi chấm công.'),
    });
  }

  saveLeaveRequest(): void {
    if (!this.selectedCinemaId) {
      this.operationsError = 'Vui lòng chọn rạp trước khi tạo đơn nghỉ.';
      return;
    }
    if (!this.leaveForm.employeeId || !this.leaveForm.leaveTypeId || !this.leaveForm.startsAt || !this.leaveForm.endsAt || !this.leaveForm.reason.trim()) {
      this.operationsError = 'Vui lòng nhập đầy đủ nhân viên, loại nghỉ, thời gian và lý do.';
      return;
    }
    if (new Date(this.leaveForm.endsAt) <= new Date(this.leaveForm.startsAt)) {
      this.operationsError = 'Thời gian kết thúc nghỉ phải sau thời gian bắt đầu.';
      return;
    }
    this.operationsSaving = true; this.operationsError = '';
    this.adminOps.createStaffLeaveRequest(this.selectedCinemaId, {
      employeeId: this.leaveForm.employeeId, leaveTypeId: this.leaveForm.leaveTypeId,
      startsAt: new Date(this.leaveForm.startsAt).toISOString(), endsAt: new Date(this.leaveForm.endsAt).toISOString(),
      reason: this.leaveForm.reason.trim(),
    }).subscribe({
      next: () => { this.operationsSaving = false; this.operationsSuccess = 'Đã tạo đơn nghỉ ở trạng thái chờ duyệt.'; this.leaveForm.reason = ''; this.loadStaffOperations(); },
      error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không tạo được đơn nghỉ.'),
    });
  }

  decideLeave(row: StaffLeaveDto, status: 'APPROVED' | 'REJECTED' | 'CANCELLED'): void {
    if (!this.selectedCinemaId) return;
    this.operationsSaving = true; this.operationsError = '';
    this.adminOps.reviewStaffLeaveRequest(row.leaveRequestId, this.selectedCinemaId, status).subscribe({
      next: () => { this.operationsSaving = false; this.operationsSuccess = 'Đã cập nhật trạng thái đơn nghỉ.'; this.loadStaffOperations(); },
      error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không cập nhật được đơn nghỉ.'),
    });
  }

  openEditStaff(): void {
    if (!this.selectedStaff) return;
    this.operationsError = '';
    this.editStaffError = '';
    const employee = this.selectedStaff;
    this.loadEditCatalogs(employee.chainId);
    this.adminOps.getEmployeeAssignments(employee.employeeId).subscribe({
      next: (assignments: EmployeeAssignmentDto[]) => {
        const current = this.pickCurrentAssignment(assignments);
        const chainCinemas = this.cinemas.filter((cinema) => cinema.status === 'ACTIVE' && cinema.chainId === employee.chainId);
        this.editStaffForm = {
          chainId: employee.chainId, employeeCode: employee.employeeCode,
          fullName: employee.fullName, phone: employee.phone || '', email: employee.email || '',
          hiredOn: employee.hiredOn || undefined,
          cinemaId: current?.cinemaId ?? chainCinemas[0]?.cinemaId ?? null,
          departmentId: current?.departmentId ?? null,
          jobPositionId: current?.jobPositionId ?? null,
        };
        this.isEditStaffOpen = true;
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => this.operationFailed(error, 'Không tải được phân công nhân viên để chỉnh sửa.'),
    });
  }

  openProvisionAccountModal(): void {
    if (!this.selectedStaff) return;
    this.provisionError = '';
    this.provisionForm = {
      accountEmail: this.selectedStaff.email || '',
      initialPassword: '',
      roleCode: 'CASHIER',
    };
    this.isProvisionAccountOpen = true;
  }

  closeProvisionAccountModal(): void {
    if (!this.provisionSaving) this.isProvisionAccountOpen = false;
  }

  submitProvisionAccount(): void {
    const employee = this.selectedStaff;
    if (!employee) return;
    const accountEmail = this.provisionForm.accountEmail.trim().toLowerCase();
    const initialPassword = this.provisionForm.initialPassword;
    const roleCode = this.provisionForm.roleCode;
    if (!accountEmail) {
      this.provisionError = 'Nhập email đăng nhập nội bộ cho nhân viên.';
      return;
    }
    if (!initialPassword || initialPassword.length < 6) {
      this.provisionError = 'Mật khẩu ban đầu phải có ít nhất 6 ký tự.';
      return;
    }
    if (!roleCode) {
      this.provisionError = 'Chọn quyền hệ thống cho tài khoản nhân viên.';
      return;
    }
    this.provisionSaving = true;
    this.provisionError = '';
    this.adminOps.provisionEmployeeAccount(employee.employeeId, {
      accountEmail,
      initialPassword,
      roleCode,
    }).subscribe({
      next: (updated) => {
        this.provisionSaving = false;
        this.isProvisionAccountOpen = false;
        const pending = updated as EmployeeDto & { pendingApproval?: boolean; message?: string };
        if (pending?.pendingApproval) {
          this.operationsSuccess = pending.message || 'Yêu cầu cấp tài khoản đã gửi tới Quản trị chuỗi để duyệt.';
          this.cdr.markForCheck();
          return;
        }
        this.staffList = this.staffList.map((item) => item.employeeId === updated.employeeId ? updated : item);
        this.selectedStaff = updated;
        this.operationsSuccess = `Đã cấp tài khoản đăng nhập ${accountEmail} (${this.roleLabel(roleCode)}) cho ${updated.fullName}.`;
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        this.provisionSaving = false;
        this.provisionError = this.sanitizeApiError(error.error?.error?.message, 'Không thể cấp tài khoản đăng nhập cho nhân viên.');
        this.cdr.markForCheck();
      },
    });
  }

  saveStaffProfile(): void {
    if (!this.selectedStaff || !this.editStaffForm) return;
    const fullName = this.editStaffForm.fullName.trim();
    const phone = (this.editStaffForm.phone || '').trim();
    const cinemaId = Number(this.editStaffForm.cinemaId);
    const departmentId = Number(this.editStaffForm.departmentId);
    const jobPositionId = Number(this.editStaffForm.jobPositionId);
    if (!fullName || !phone) {
      this.editStaffError = 'Vui lòng nhập đầy đủ họ tên và số điện thoại.';
      return;
    }
    if (!cinemaId || !departmentId || !jobPositionId) {
      this.editStaffError = 'Vui lòng chọn đầy đủ rạp làm việc, phòng ban và chức vụ.';
      return;
    }
    this.editStaffError = '';
    this.operationsSaving = true;
    const req: EmployeeCreateRequest = {
      ...this.editStaffForm,
      fullName,
      phone,
      email: this.editStaffForm.email?.trim() || '',
      cinemaId,
      departmentId,
      jobPositionId,
    };
    this.adminOps.updateEmployee(this.selectedStaff.employeeId, req).subscribe({
      next: (updated) => {
        this.isEditStaffOpen = false;
        this.operationsSaving = false;
        const pending = updated as EmployeeDto & { pendingApproval?: boolean; message?: string };
        this.operationsSuccess = pending?.pendingApproval
          ? (pending.message || 'Yêu cầu cập nhật hồ sơ đã gửi tới Quản trị chuỗi để duyệt.')
          : 'Đã cập nhật hồ sơ nhân viên.';
        this.loadStaff();
        this.cdr.markForCheck();
      },
      error: (error: HttpErrorResponse) => {
        this.editStaffError = this.sanitizeApiError(error.error?.error?.message, 'Không cập nhật được hồ sơ nhân viên.');
        this.operationsSaving = false;
        this.cdr.markForCheck();
      },
    });
  }

  getInitials(name: string): string {
    if (!name) return 'NV';
    const parts = name.trim().split(' ');
    if (parts.length === 1) return parts[0].substring(0, 2).toUpperCase();
    return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
  }

  openCreateModal(): void {
    this.saveError = '';
    this.saveSuccess = '';
    this.newStaff.employeeCode = '';
    this.newStaff.fullName = '';
    this.newStaff.dateOfBirth = '';
    this.newStaff.phone = '';
    this.newStaff.email = '';
    this.newStaff.accountMode = 'NONE';
    this.newStaff.accountEmail = '';
    this.newStaff.initialPassword = '';
    this.newStaff.roleCode = '';
    this.newStaff.cinemaId = null;
    this.newStaff.departmentId = null;
    this.newStaff.jobPositionId = null;
    this.newStaff.hiredOn = new Date().toISOString().substring(0, 10);
    this.isModalOpen = true;
  }

  closeCreateModal(): void {
    this.isModalOpen = false;
  }

  openCatalogModal(kind: 'departments' | 'job-positions' = 'departments'): void {
    this.catalogError = '';
    this.newCatalog = { kind, code: '', name: '' };
    this.editingCatalogId = null;
    this.catalogStatus = 'ACTIVE';
    this.isCatalogModalOpen = true;
  }

  editCatalogItem(kind: 'departments' | 'job-positions', item: HrCatalogItem): void {
    this.newCatalog = { kind, code: item.code, name: item.name };
    this.editingCatalogId = item.id;
    this.catalogStatus = item.status === 'ACTIVE' ? 'ACTIVE' : 'INACTIVE';
    this.catalogError = '';
    this.isCatalogModalOpen = true;
  }

  closeCatalogModal(): void { this.isCatalogModalOpen = false; }

  submitCatalog(): void {
    const chainId = Number(this.newStaff.chainId);
    if (!chainId) {
      this.catalogError = 'Tạo chuỗi thật trước tại mục Tổ chức & rạp.';
      return;
    }
    if (!this.newCatalog.code.trim() || !this.newCatalog.name.trim()) {
      this.catalogError = 'Nhập mã và tên danh mục.';
      return;
    }
    this.isCatalogSaving = true;
    this.catalogError = '';
    const request = {
      chainId,
      code: this.newCatalog.code.trim(),
      name: this.newCatalog.name.trim(),
      status: this.catalogStatus,
    };
    const save$ = this.editingCatalogId
      ? this.adminOps.updateHrCatalog(this.newCatalog.kind, this.editingCatalogId, request)
      : this.adminOps.createHrCatalog(this.newCatalog.kind, { ...request, status: 'ACTIVE' });
    save$.subscribe((created) => {
      this.isCatalogSaving = false;
      if (!created) {
        this.catalogError = 'Không tạo được danh mục. Kiểm tra mã đã tồn tại và quyền của tài khoản.';
        this.cdr.markForCheck();
        return;
      }
      if (this.newCatalog.kind === 'departments') {
        this.catalogDepartments = this.replaceCatalog(this.catalogDepartments, created);
        this.departments = this.catalogDepartments.filter((item) => item.status === 'ACTIVE');
        if (!this.editingCatalogId && created.status === 'ACTIVE') this.newStaff.departmentId = created.id;
      } else {
        this.catalogJobPositions = this.replaceCatalog(this.catalogJobPositions, created);
        this.jobPositions = this.catalogJobPositions.filter((item) => item.status === 'ACTIVE');
        if (!this.editingCatalogId && created.status === 'ACTIVE') this.newStaff.jobPositionId = created.id;
      }
      this.closeCatalogModal();
      this.cdr.markForCheck();
    });
  }

  private replaceCatalog(items: HrCatalogItem[], saved: HrCatalogItem): HrCatalogItem[] {
    return items.some((item) => item.id === saved.id)
      ? items.map((item) => item.id === saved.id ? saved : item)
      : [...items, saved];
  }

  submitCreateStaff(): void {
    if (!this.newStaff.employeeCode.trim() || !this.newStaff.fullName.trim()) {
      this.saveError = 'Vui lòng nhập mã nhân viên và họ tên.';
      return;
    }
    if (!this.newStaff.chainId || !this.newStaff.cinemaId || !this.newStaff.departmentId || !this.newStaff.jobPositionId) {
      this.saveError = 'Chọn chuỗi, rạp, phòng ban và chức vụ trước khi lưu.';
      return;
    }
    const loginEmail = this.newStaff.accountEmail.trim() || this.newStaff.email.trim();
    if (this.newStaff.accountMode === 'CREATE') {
      if (!loginEmail) {
        this.saveError = 'Nhập email đăng nhập cho tài khoản nhân viên.';
        return;
      }
      if (this.newStaff.initialPassword.length < 6) {
        this.saveError = 'Mật khẩu ban đầu phải có ít nhất 6 ký tự.';
        return;
      }
      if (!this.newStaff.roleCode) {
        this.saveError = 'Chọn quyền hệ thống cho tài khoản nhân viên.';
        return;
      }
    }

    this.isSaving = true;
    this.saveError = '';

    const req: EmployeeCreateRequest = {
      chainId: Number(this.newStaff.chainId),
      employeeCode: this.newStaff.employeeCode.trim(),
      fullName: this.newStaff.fullName.trim(),
      dateOfBirth: this.newStaff.dateOfBirth || undefined,
      phone: this.newStaff.phone.trim(),
      email: this.newStaff.email.trim(),
      hiredOn: this.newStaff.hiredOn || undefined,
      accountMode: this.newStaff.accountMode,
      accountEmail: loginEmail || undefined,
      initialPassword: this.newStaff.accountMode === 'CREATE' ? this.newStaff.initialPassword : undefined,
      roleCode: this.newStaff.roleCode || undefined,
      cinemaId: Number(this.newStaff.cinemaId),
      departmentId: Number(this.newStaff.departmentId),
      jobPositionId: Number(this.newStaff.jobPositionId),
    };

    this.adminOps.createEmployee(req).subscribe((created) => {
      this.isSaving = false;
      const pending = created as (EmployeeDto & { pendingApproval?: boolean; message?: string }) | null;
      if (pending?.pendingApproval) {
        this.saveSuccess = pending.message || 'Yêu cầu tạo nhân viên đã gửi tới Quản trị chuỗi để kiểm duyệt.';
        this.closeCreateModal();
        this.cdr.markForCheck();
        return;
      }
      if (created) {
        const cinemaName = this.activeCinemas.find((item) => item.cinemaId === req.cinemaId)?.cinemaName || 'rạp đã chọn';
        const departmentName = this.departments.find((item) => item.id === req.departmentId)?.name || 'phòng ban đã chọn';
        const positionName = this.jobPositions.find((item) => item.id === req.jobPositionId)?.name || 'chức vụ đã chọn';
        const accountMessage = this.newStaff.accountMode === 'NONE'
          ? 'Chưa tạo tài khoản đăng nhập.'
          : `Đã tạo tài khoản nhân viên ${req.accountEmail} và cấp quyền ${this.roleLabel(req.roleCode || '')}.`;
        this.saveSuccess = `Đã lưu ${created.fullName} (${created.employeeCode}), chức vụ ${positionName} tại ${departmentName} · ${cinemaName}. ${accountMessage}`;
        this.closeCreateModal();
        this.loadStaff();
        this.loadEmployeeOptions();
      } else {
        this.saveError = 'Không thể lưu hồ sơ. Kiểm tra mã nhân viên, email và dữ liệu tài khoản.';
      }
      this.cdr.markForCheck();
    }, (error: HttpErrorResponse) => {
      this.isSaving = false;
      this.saveError = error.error?.error?.message || 'Không thể lưu hồ sơ và tài khoản. Vui lòng kiểm tra thông tin.';
      this.cdr.markForCheck();
    });
  }

  private roleLabel(roleCode: string): string {
    return ({
      CHAIN_ADMIN: 'Quản trị chuỗi',
      CINEMA_MANAGER: 'Quản lý rạp',
      HR: 'Nhân sự',
      CASHIER: 'Thu ngân',
      USHER: 'Soát vé',
    } as Record<string, string>)[roleCode] || roleCode;
  }
}
