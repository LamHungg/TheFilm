package vn.thefilm.backend.dto;

import java.time.OffsetDateTime;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import vn.thefilm.backend.enums.AttendanceStatus;
import vn.thefilm.backend.enums.LeaveRequestStatus;
import vn.thefilm.backend.enums.ShiftAssignmentStatus;

public final class StaffOperationsDtos {
    private StaffOperationsDtos() { }

    public record ShiftRequest(@NotNull @Positive Long employeeId, @NotNull @Positive Long cinemaId,
            @NotNull OffsetDateTime startsAt, @NotNull OffsetDateTime endsAt,
            @Size(max = 40) String dutyCode) { }
    public record ShiftStatusRequest(@NotNull ShiftAssignmentStatus status) { }
    public record ShiftDto(Long shiftAssignmentId, Long employeeId, String employeeCode, String employeeName,
            Long cinemaId, String cinemaName, OffsetDateTime startsAt, OffsetDateTime endsAt,
            String dutyCode, ShiftAssignmentStatus status, OffsetDateTime clockInAt,
            OffsetDateTime clockOutAt, AttendanceStatus attendanceStatus, String attendanceNote) { }

    public record AttendanceNoteRequest(@Size(max = 1000) String note) { }
    public record AttendanceReviewRequest(@NotNull AttendanceStatus status,
            @NotBlank @Size(max = 1000) String reason) { }
    public record AttendanceDto(Long attendanceRecordId, Long shiftAssignmentId, Long employeeId,
            String employeeCode, String employeeName, String cinemaName, OffsetDateTime startsAt,
            OffsetDateTime endsAt, OffsetDateTime clockInAt, OffsetDateTime clockOutAt,
            AttendanceStatus status, String note) { }

    public record LeaveTypeDto(Long leaveTypeId, String leaveCode, String leaveName, boolean paid) { }
    public record LeaveRequestCreate(@NotNull @Positive Long employeeId, @NotNull @Positive Long leaveTypeId,
            @NotNull OffsetDateTime startsAt, @NotNull OffsetDateTime endsAt,
            @NotBlank @Size(max = 1000) String reason) { }
    public record LeaveDecisionRequest(@NotNull LeaveRequestStatus status) { }
    public record LeaveDto(Long leaveRequestId, Long employeeId, String employeeCode, String employeeName,
            Long leaveTypeId, String leaveTypeName, boolean paid, OffsetDateTime startsAt,
            OffsetDateTime endsAt, String reason, LeaveRequestStatus status,
            OffsetDateTime requestedAt, OffsetDateTime reviewedAt) { }
}
