package vn.thefilm.backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import vn.thefilm.backend.dto.StaffOperationsDtos.*;
import vn.thefilm.backend.enums.LeaveRequestStatus;
import vn.thefilm.backend.enums.ShiftAssignmentStatus;

public interface StaffOperationsService {
    List<ShiftDto> shifts(Long cinemaId, OffsetDateTime from, OffsetDateTime to);
    ShiftDto createShift(ShiftRequest request, AdminActionContext context);
    ShiftDto updateShiftStatus(Long id, Long cinemaId, ShiftAssignmentStatus status, AdminActionContext context);
    List<AttendanceDto> attendance(Long cinemaId, OffsetDateTime from, OffsetDateTime to);
    AttendanceDto clockIn(Long shiftId, Long cinemaId, String note, AdminActionContext context);
    AttendanceDto clockOut(Long shiftId, Long cinemaId, String note, AdminActionContext context);
    AttendanceDto reviewAttendance(Long shiftId, Long cinemaId, AttendanceReviewRequest request,
            AdminActionContext context);
    List<LeaveTypeDto> leaveTypes();
    List<LeaveDto> leaveRequests(Long cinemaId);
    LeaveDto createLeaveRequest(LeaveRequestCreate request, Long cinemaId, AdminActionContext context);
    LeaveDto reviewLeaveRequest(Long id, Long cinemaId, LeaveRequestStatus status, AdminActionContext context);
}
