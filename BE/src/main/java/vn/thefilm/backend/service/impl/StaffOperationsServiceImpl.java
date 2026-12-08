package vn.thefilm.backend.service.impl;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import vn.thefilm.backend.dto.StaffOperationsDtos.*;
import vn.thefilm.backend.entity.*;
import vn.thefilm.backend.enums.*;
import vn.thefilm.backend.exception.ResourceNotFoundException;
import vn.thefilm.backend.repository.*;
import vn.thefilm.backend.service.AdminActionContext;
import vn.thefilm.backend.service.StaffOperationsService;

@Service
@Transactional(readOnly = true)
public class StaffOperationsServiceImpl implements StaffOperationsService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final ShiftAssignmentRepository shifts;
    private final AttendanceRecordRepository attendanceRecords;
    private final LeaveTypeRepository leaveTypes;
    private final LeaveRequestRepository leaveRequests;
    private final EmployeeRepository employees;
    private final EmployeeAssignmentRepository employeeAssignments;
    private final CinemaRepository cinemas;
    private final AdminAudit audit;
    @PersistenceContext private EntityManager em;

    public StaffOperationsServiceImpl(ShiftAssignmentRepository shifts,
            AttendanceRecordRepository attendanceRecords, LeaveTypeRepository leaveTypes,
            LeaveRequestRepository leaveRequests, EmployeeRepository employees,
            EmployeeAssignmentRepository employeeAssignments, CinemaRepository cinemas, AdminAudit audit) {
        this.shifts = shifts;
        this.attendanceRecords = attendanceRecords;
        this.leaveTypes = leaveTypes;
        this.leaveRequests = leaveRequests;
        this.employees = employees;
        this.employeeAssignments = employeeAssignments;
        this.cinemas = cinemas;
        this.audit = audit;
    }

    @Override
    public List<ShiftDto> shifts(Long cinemaId, OffsetDateTime from, OffsetDateTime to) {
        validateRange(from, to);
        requireCinema(cinemaId);
        return shifts.findOverlappingCinemaShifts(cinemaId, from, to).stream().map(this::shiftDto).toList();
    }

    @Override
    @Transactional
    public ShiftDto createShift(ShiftRequest request, AdminActionContext context) {
        validateRange(request.startsAt(), request.endsAt());
        EmployeeEntity employee = em.find(EmployeeEntity.class, request.employeeId(), LockModeType.PESSIMISTIC_WRITE);
        if (employee == null) throw missing("nhân viên");
        if (employee.getStatus() != EmployeeStatus.ACTIVE) conflict("Chỉ xếp ca cho nhân viên đang làm việc.");
        CinemaEntity cinema = cinemas.findById(request.cinemaId()).orElseThrow(() -> missing("rạp"));
        if (cinema.getStatus() != CinemaStatus.ACTIVE || !isAssignedToCinema(employee.getEmployeeId(), cinema.getCinemaId(),
                request.startsAt(), request.endsAt())) {
            throw new IllegalArgumentException("Nhân viên cần có phân công đang hiệu lực tại rạp trong thời gian của ca.");
        }
        if (shifts.countEmployeeOverlaps(employee.getEmployeeId(), request.startsAt(), request.endsAt()) > 0) {
            conflict("Nhân viên đã có ca khác trùng thời gian.");
        }
        if (hasApprovedLeaveOverlap(employee.getEmployeeId(), request.startsAt(), request.endsAt())) {
            conflict("Nhân viên đang có đơn nghỉ đã duyệt trong thời gian này.");
        }
        ShiftAssignmentEntity shift = shifts.saveAndFlush(new ShiftAssignmentEntity(employee, cinema,
                request.startsAt(), request.endsAt(), trimToNull(request.dutyCode()), actor(context)));
        attendanceRecords.saveAndFlush(new AttendanceRecordEntity(shift));
        audit.record(context, "STAFF_SHIFT_CREATED", "SHIFT_ASSIGNMENT", shift.getShiftAssignmentId(),
                Map.of(), shiftSnapshot(shift));
        return shiftDto(shift);
    }

    @Override
    @Transactional
    public ShiftDto updateShiftStatus(Long id, Long cinemaId, ShiftAssignmentStatus next, AdminActionContext context) {
        ShiftAssignmentEntity shift = shifts.findDetailedByIdAndCinema(id, cinemaId).orElseThrow(() -> missing("ca làm"));
        ShiftAssignmentStatus current = shift.getStatus();
        boolean allowed = (current == ShiftAssignmentStatus.PLANNED
                    && (next == ShiftAssignmentStatus.CONFIRMED || next == ShiftAssignmentStatus.CANCELLED))
                || (current == ShiftAssignmentStatus.CONFIRMED
                    && (next == ShiftAssignmentStatus.COMPLETED || next == ShiftAssignmentStatus.CANCELLED));
        if (!allowed) conflict("Không thể chuyển ca từ " + current + " sang " + next + ".");
        if (next == ShiftAssignmentStatus.COMPLETED) {
            AttendanceRecordEntity attendance = attendanceRecords.findByShiftAssignment_ShiftAssignmentId(id)
                    .orElseThrow(() -> missing("bản ghi chấm công"));
            if (attendance.getStatus() != AttendanceStatus.APPROVED) {
                conflict("Chỉ hoàn tất ca sau khi chấm công được duyệt.");
            }
        }
        Map<String, Object> before = shiftSnapshot(shift);
        shift.updateStatus(next);
        audit.record(context, "STAFF_SHIFT_STATUS_CHANGED", "SHIFT_ASSIGNMENT", id, before, shiftSnapshot(shift));
        return shiftDto(shift);
    }

    @Override
    public List<AttendanceDto> attendance(Long cinemaId, OffsetDateTime from, OffsetDateTime to) {
        validateRange(from, to);
        requireCinema(cinemaId);
        return shifts.findOverlappingCinemaShifts(cinemaId, from, to).stream().map(this::attendanceDto).toList();
    }

    @Override
    @Transactional
    public AttendanceDto clockIn(Long shiftId, Long cinemaId, String note, AdminActionContext context) {
        ShiftAssignmentEntity shift = shifts.findDetailedByIdAndCinema(shiftId, cinemaId).orElseThrow(() -> missing("ca làm"));
        if (shift.getStatus() == ShiftAssignmentStatus.CANCELLED) conflict("Ca đã bị hủy.");
        AttendanceRecordEntity record = attendanceRecords.findByShiftAssignment_ShiftAssignmentId(shiftId)
                .orElseGet(() -> attendanceRecords.save(new AttendanceRecordEntity(shift)));
        if (record.getClockInAt() != null || record.getStatus() != AttendanceStatus.OPEN) {
            conflict("Ca này đã ghi nhận giờ vào hoặc đã gửi chấm công.");
        }
        OffsetDateTime now = OffsetDateTime.now(BUSINESS_ZONE);
        record.clockIn(now, trimToNull(note));
        audit.record(context, "STAFF_CLOCK_IN", "ATTENDANCE_RECORD", record.getAttendanceRecordId(),
                Map.of("status", AttendanceStatus.OPEN.name()), attendanceSnapshot(record));
        return attendanceDto(shift);
    }

    @Override
    @Transactional
    public AttendanceDto clockOut(Long shiftId, Long cinemaId, String note, AdminActionContext context) {
        ShiftAssignmentEntity shift = shifts.findDetailedByIdAndCinema(shiftId, cinemaId).orElseThrow(() -> missing("ca làm"));
        AttendanceRecordEntity record = attendanceRecords.findByShiftAssignment_ShiftAssignmentId(shiftId)
                .orElseThrow(() -> missing("bản ghi chấm công"));
        if (record.getClockInAt() == null) conflict("Cần ghi giờ vào trước khi ghi giờ ra.");
        if (record.getClockOutAt() != null || record.getStatus() != AttendanceStatus.OPEN) {
            conflict("Chấm công này đã được gửi duyệt hoặc đã hoàn tất.");
        }
        OffsetDateTime now = OffsetDateTime.now(BUSINESS_ZONE);
        if (now.isBefore(record.getClockInAt())) conflict("Giờ ra không thể trước giờ vào.");
        Map<String, Object> before = attendanceSnapshot(record);
        record.clockOut(now, trimToNull(note));
        audit.record(context, "STAFF_CLOCK_OUT_SUBMITTED", "ATTENDANCE_RECORD", record.getAttendanceRecordId(),
                before, attendanceSnapshot(record));
        return attendanceDto(shift);
    }

    @Override
    @Transactional
    public AttendanceDto reviewAttendance(Long shiftId, Long cinemaId, AttendanceReviewRequest request,
            AdminActionContext context) {
        ShiftAssignmentEntity shift = shifts.findDetailedByIdAndCinema(shiftId, cinemaId).orElseThrow(() -> missing("ca làm"));
        AttendanceRecordEntity record = attendanceRecords.findByShiftAssignment_ShiftAssignmentId(shiftId)
                .orElseThrow(() -> missing("bản ghi chấm công"));
        if (record.getStatus() != AttendanceStatus.SUBMITTED) conflict("Chỉ duyệt bản ghi đã gửi chấm công.");
        if (request.status() != AttendanceStatus.APPROVED && request.status() != AttendanceStatus.REJECTED) {
            throw new IllegalArgumentException("Chọn trạng thái duyệt hoặc từ chối chấm công.");
        }
        Map<String, Object> before = attendanceSnapshot(record);
        record.review(request.status(), actor(context), OffsetDateTime.now(BUSINESS_ZONE), request.reason().trim());
        audit.record(context, "STAFF_ATTENDANCE_REVIEWED", "ATTENDANCE_RECORD", record.getAttendanceRecordId(),
                before, attendanceSnapshot(record));
        if (request.status() == AttendanceStatus.APPROVED && shift.getStatus() == ShiftAssignmentStatus.CONFIRMED) {
            Map<String, Object> shiftBefore = shiftSnapshot(shift);
            shift.updateStatus(ShiftAssignmentStatus.COMPLETED);
            audit.record(context, "STAFF_SHIFT_STATUS_CHANGED", "SHIFT_ASSIGNMENT", shift.getShiftAssignmentId(),
                    shiftBefore, shiftSnapshot(shift));
        }
        return attendanceDto(shift);
    }

    @Override
    public List<LeaveTypeDto> leaveTypes() {
        return leaveTypes.findByStatusOrderByLeaveNameAsc("ACTIVE").stream()
                .map(type -> new LeaveTypeDto(type.getLeaveTypeId(), type.getLeaveCode(), type.getLeaveName(), type.isPaid()))
                .toList();
    }

    @Override
    public List<LeaveDto> leaveRequests(Long cinemaId) {
        requireCinema(cinemaId);
        return leaveRequests.findAllDetailed().stream()
                .filter(request -> isAssignedToCinemaDuring(request.getEmployee().getEmployeeId(), cinemaId,
                        request.getStartsAt(), request.getEndsAt()))
                .map(this::leaveDto).toList();
    }

    @Override
    @Transactional
    public LeaveDto createLeaveRequest(LeaveRequestCreate request, Long cinemaId, AdminActionContext context) {
        validateRange(request.startsAt(), request.endsAt());
        EmployeeEntity employee = em.find(EmployeeEntity.class, request.employeeId(), LockModeType.PESSIMISTIC_WRITE);
        if (employee == null) throw missing("nhân viên");
        if (employee.getStatus() != EmployeeStatus.ACTIVE) conflict("Chỉ tạo đơn nghỉ cho nhân viên đang làm việc.");
        if (!isAssignedToCinemaDuring(employee.getEmployeeId(), cinemaId, request.startsAt(), request.endsAt())) {
            throw new IllegalArgumentException("Nhân viên không có phân công hiệu lực tại rạp trong khoảng nghỉ đã chọn.");
        }
        LeaveTypeEntity leaveType = leaveTypes.findByLeaveTypeIdAndStatus(request.leaveTypeId(), "ACTIVE")
                .orElseThrow(() -> missing("loại nghỉ"));
        boolean overlap = leaveRequests.findByEmployee_EmployeeIdOrderByRequestedAtDesc(employee.getEmployeeId()).stream()
                .anyMatch(existing -> existing.getStatus() != LeaveRequestStatus.REJECTED
                        && existing.getStatus() != LeaveRequestStatus.CANCELLED
                        && overlaps(existing.getStartsAt(), existing.getEndsAt(), request.startsAt(), request.endsAt()));
        if (overlap) conflict("Nhân viên đã có đơn nghỉ khác trùng thời gian.");
        LeaveRequestEntity saved = leaveRequests.saveAndFlush(new LeaveRequestEntity(employee, leaveType,
                request.startsAt(), request.endsAt(), trimToNull(request.reason()), actorRequired(context)));
        audit.record(context, "STAFF_LEAVE_REQUEST_CREATED", "LEAVE_REQUEST", saved.getLeaveRequestId(),
                Map.of(), leaveSnapshot(saved));
        return leaveDto(saved);
    }

    @Override
    @Transactional
    public LeaveDto reviewLeaveRequest(Long id, Long cinemaId, LeaveRequestStatus next, AdminActionContext context) {
        LeaveRequestEntity request = leaveRequests.findDetailedById(id).orElseThrow(() -> missing("đơn nghỉ"));
        if (!isAssignedToCinemaDuring(request.getEmployee().getEmployeeId(), cinemaId,
                request.getStartsAt(), request.getEndsAt())) throw missing("đơn nghỉ");
        if (request.getStatus() != LeaveRequestStatus.PENDING) conflict("Chỉ xử lý đơn nghỉ đang chờ duyệt.");
        if (next != LeaveRequestStatus.APPROVED && next != LeaveRequestStatus.REJECTED
                && next != LeaveRequestStatus.CANCELLED) {
            throw new IllegalArgumentException("Trạng thái xử lý đơn nghỉ không hợp lệ.");
        }
        if (next == LeaveRequestStatus.APPROVED
                && !shifts.findOverlappingCinemaShifts(cinemaId, request.getStartsAt(), request.getEndsAt()).stream()
                    .filter(shift -> shift.getEmployee().getEmployeeId().equals(request.getEmployee().getEmployeeId()))
                    .filter(shift -> shift.getStatus() != ShiftAssignmentStatus.CANCELLED).toList().isEmpty()) {
            conflict("Nhân viên có ca đã xếp trong khoảng nghỉ; hãy xử lý ca trước khi duyệt.");
        }
        Map<String, Object> before = leaveSnapshot(request);
        request.review(next, actor(context), OffsetDateTime.now(BUSINESS_ZONE));
        audit.record(context, "STAFF_LEAVE_REQUEST_REVIEWED", "LEAVE_REQUEST", id, before, leaveSnapshot(request));
        return leaveDto(request);
    }

    private boolean isAssignedToCinema(Long employeeId, Long cinemaId, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        if (!startsAt.atZoneSameInstant(BUSINESS_ZONE).toLocalDate()
                .equals(endsAt.minusNanos(1).atZoneSameInstant(BUSINESS_ZONE).toLocalDate())) {
            return isAssignedToCinemaDuring(employeeId, cinemaId, startsAt, endsAt);
        }
        return employeeAssignments.findActiveAssignments(employeeId, startsAt.atZoneSameInstant(BUSINESS_ZONE).toLocalDate())
                .stream().anyMatch(assignment -> assignment.getCinema().getCinemaId().equals(cinemaId));
    }

    private boolean isAssignedToCinemaDuring(Long employeeId, Long cinemaId, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        var startDate = startsAt.atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
        var endDate = endsAt.minusNanos(1).atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
        return employeeAssignments.findByEmployee_EmployeeIdOrderByValidFromDesc(employeeId).stream()
                .anyMatch(assignment -> assignment.getCinema().getCinemaId().equals(cinemaId)
                        && assignment.getAssignmentStatus() == EmployeeAssignmentStatus.ACTIVE
                        && !assignment.getValidFrom().isAfter(startDate)
                        && (assignment.getValidTo() == null || assignment.getValidTo().isAfter(endDate)));
    }

    private boolean hasApprovedLeaveOverlap(Long employeeId, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        return leaveRequests.findByEmployee_EmployeeIdOrderByRequestedAtDesc(employeeId).stream()
                .anyMatch(request -> request.getStatus() == LeaveRequestStatus.APPROVED
                        && overlaps(request.getStartsAt(), request.getEndsAt(), startsAt, endsAt));
    }

    private ShiftDto shiftDto(ShiftAssignmentEntity shift) {
        AttendanceRecordEntity record = attendanceRecords.findByShiftAssignment_ShiftAssignmentId(shift.getShiftAssignmentId()).orElse(null);
        return new ShiftDto(shift.getShiftAssignmentId(), shift.getEmployee().getEmployeeId(),
                shift.getEmployee().getEmployeeCode(), shift.getEmployee().getFullName(),
                shift.getCinema().getCinemaId(), shift.getCinema().getCinemaName(),
                shift.getStartsAt(), shift.getEndsAt(), shift.getDutyCode(), shift.getStatus(),
                record == null ? null : record.getClockInAt(), record == null ? null : record.getClockOutAt(),
                record == null ? AttendanceStatus.OPEN : record.getStatus(), record == null ? null : record.getNote());
    }

    private AttendanceDto attendanceDto(ShiftAssignmentEntity shift) {
        AttendanceRecordEntity record = attendanceRecords.findByShiftAssignment_ShiftAssignmentId(shift.getShiftAssignmentId()).orElse(null);
        return new AttendanceDto(record == null ? null : record.getAttendanceRecordId(), shift.getShiftAssignmentId(),
                shift.getEmployee().getEmployeeId(), shift.getEmployee().getEmployeeCode(),
                shift.getEmployee().getFullName(), shift.getCinema().getCinemaName(), shift.getStartsAt(),
                shift.getEndsAt(), record == null ? null : record.getClockInAt(),
                record == null ? null : record.getClockOutAt(),
                record == null ? AttendanceStatus.OPEN : record.getStatus(), record == null ? null : record.getNote());
    }

    private LeaveDto leaveDto(LeaveRequestEntity request) {
        LeaveTypeEntity type = request.getLeaveType();
        return new LeaveDto(request.getLeaveRequestId(), request.getEmployee().getEmployeeId(),
                request.getEmployee().getEmployeeCode(), request.getEmployee().getFullName(),
                type.getLeaveTypeId(), type.getLeaveName(), type.isPaid(), request.getStartsAt(), request.getEndsAt(),
                request.getReason(), request.getStatus(), request.getRequestedAt(), request.getReviewedAt());
    }

    private Map<String, Object> shiftSnapshot(ShiftAssignmentEntity shift) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("employeeId", shift.getEmployee().getEmployeeId());
        values.put("cinemaId", shift.getCinema().getCinemaId());
        values.put("startsAt", shift.getStartsAt().toString());
        values.put("endsAt", shift.getEndsAt().toString());
        values.put("dutyCode", shift.getDutyCode());
        values.put("status", shift.getStatus().name());
        return values;
    }

    private Map<String, Object> attendanceSnapshot(AttendanceRecordEntity record) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("shiftAssignmentId", record.getShiftAssignment().getShiftAssignmentId());
        values.put("clockInAt", record.getClockInAt() == null ? null : record.getClockInAt().toString());
        values.put("clockOutAt", record.getClockOutAt() == null ? null : record.getClockOutAt().toString());
        values.put("status", record.getStatus().name());
        values.put("note", record.getNote());
        return values;
    }

    private Map<String, Object> leaveSnapshot(LeaveRequestEntity request) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("employeeId", request.getEmployee().getEmployeeId());
        values.put("leaveTypeId", request.getLeaveType().getLeaveTypeId());
        values.put("startsAt", request.getStartsAt().toString());
        values.put("endsAt", request.getEndsAt().toString());
        values.put("status", request.getStatus().name());
        values.put("reason", request.getReason());
        return values;
    }

    private CinemaEntity requireCinema(Long cinemaId) {
        CinemaEntity cinema = cinemas.findById(cinemaId).orElseThrow(() -> missing("rạp"));
        if (cinema.getStatus() != CinemaStatus.ACTIVE) throw missing("rạp");
        return cinema;
    }

    private AppUserEntity actor(AdminActionContext context) {
        return context.actorUserId() == null ? null : em.getReference(AppUserEntity.class, context.actorUserId());
    }

    private AppUserEntity actorRequired(AdminActionContext context) {
        if (context.actorUserId() == null) throw new IllegalStateException("Không xác định được người tạo đơn nghỉ.");
        return em.getReference(AppUserEntity.class, context.actorUserId());
    }

    private static void validateRange(OffsetDateTime startsAt, OffsetDateTime endsAt) {
        if (startsAt == null || endsAt == null || !endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("Thời điểm kết thúc phải sau thời điểm bắt đầu.");
        }
    }

    private static boolean overlaps(OffsetDateTime aStart, OffsetDateTime aEnd,
            OffsetDateTime bStart, OffsetDateTime bEnd) {
        return aStart.isBefore(bEnd) && aEnd.isAfter(bStart);
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private static ResourceNotFoundException missing(String type) {
        return new ResourceNotFoundException("Không tìm thấy " + type + ".");
    }

    private static void conflict(String message) { throw new ResponseStatusException(HttpStatus.CONFLICT, message); }
}
