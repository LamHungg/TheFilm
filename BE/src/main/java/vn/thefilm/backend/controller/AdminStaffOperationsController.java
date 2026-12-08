package vn.thefilm.backend.controller;

import java.time.OffsetDateTime;
import java.util.List;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import vn.thefilm.backend.dto.ApiResponse;
import vn.thefilm.backend.dto.StaffOperationsDtos.*;
import vn.thefilm.backend.security.TheFilmUserPrincipal;
import vn.thefilm.backend.service.AdminActionContext;
import vn.thefilm.backend.service.StaffOperationsService;
import vn.thefilm.backend.enums.ShiftAssignmentStatus;

@RestController
@Validated
@RequestMapping("/api/v1/admin/employees")
@PreAuthorize("@adminModuleAccess.canAccess(authentication, 'STAFF')")
public class AdminStaffOperationsController {
    private final StaffOperationsService service;

    public AdminStaffOperationsController(StaffOperationsService service) { this.service = service; }

    @GetMapping("/shift-assignments")
    public ApiResponse<List<ShiftDto>> shifts(@RequestParam @Positive Long cinemaId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        return ApiResponse.success(service.shifts(cinemaId, from, to));
    }

    @PostMapping("/shift-assignments")
    @PreAuthorize("hasAnyRole('CHAIN_ADMIN','HR','CINEMA_MANAGER')")
    public ApiResponse<ShiftDto> createShift(@Valid @RequestBody ShiftRequest request,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        return ApiResponse.success(service.createShift(request,
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }

    @PatchMapping("/shift-assignments/{id}/status")
    @PreAuthorize("hasAnyRole('CHAIN_ADMIN','HR','CINEMA_MANAGER')")
    public ApiResponse<ShiftDto> shiftStatus(@PathVariable @Positive Long id,
            @RequestParam @Positive Long cinemaId, @Valid @RequestBody ShiftStatusRequest request,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        return ApiResponse.success(service.updateShiftStatus(id, cinemaId, request.status(),
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }

    @GetMapping("/attendance")
    public ApiResponse<List<AttendanceDto>> attendance(@RequestParam @Positive Long cinemaId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        return ApiResponse.success(service.attendance(cinemaId, from, to));
    }

    @PostMapping("/attendance/{shiftId}/clock-in")
    @PreAuthorize("hasAnyRole('CHAIN_ADMIN','HR','CINEMA_MANAGER')")
    public ApiResponse<AttendanceDto> clockIn(@PathVariable @Positive Long shiftId,
            @RequestParam @Positive Long cinemaId, @RequestBody(required = false) AttendanceNoteRequest request,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        return ApiResponse.success(service.clockIn(shiftId, cinemaId, request == null ? null : request.note(),
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }

    @PostMapping("/attendance/{shiftId}/clock-out")
    @PreAuthorize("hasAnyRole('CHAIN_ADMIN','HR','CINEMA_MANAGER')")
    public ApiResponse<AttendanceDto> clockOut(@PathVariable @Positive Long shiftId,
            @RequestParam @Positive Long cinemaId, @RequestBody(required = false) AttendanceNoteRequest request,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        return ApiResponse.success(service.clockOut(shiftId, cinemaId, request == null ? null : request.note(),
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }

    @PostMapping("/attendance/{shiftId}/review")
    @PreAuthorize("hasAnyRole('CHAIN_ADMIN','HR','CINEMA_MANAGER')")
    public ApiResponse<AttendanceDto> reviewAttendance(@PathVariable @Positive Long shiftId,
            @RequestParam @Positive Long cinemaId, @Valid @RequestBody AttendanceReviewRequest request,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        return ApiResponse.success(service.reviewAttendance(shiftId, cinemaId, request,
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }

    @GetMapping("/leave-types")
    public ApiResponse<List<LeaveTypeDto>> leaveTypes() { return ApiResponse.success(service.leaveTypes()); }

    @GetMapping("/leave-requests")
    public ApiResponse<List<LeaveDto>> leaveRequests(@RequestParam @Positive Long cinemaId) {
        return ApiResponse.success(service.leaveRequests(cinemaId));
    }

    @PostMapping("/leave-requests")
    @PreAuthorize("hasAnyRole('CHAIN_ADMIN','HR','CINEMA_MANAGER')")
    public ApiResponse<LeaveDto> createLeaveRequest(@Valid @RequestBody LeaveRequestCreate request,
            @RequestParam @Positive Long cinemaId, @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        return ApiResponse.success(service.createLeaveRequest(request, cinemaId,
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }

    @PatchMapping("/leave-requests/{id}/status")
    @PreAuthorize("hasAnyRole('CHAIN_ADMIN','HR','CINEMA_MANAGER')")
    public ApiResponse<LeaveDto> reviewLeaveRequest(@PathVariable @Positive Long id,
            @RequestParam @Positive Long cinemaId, @Valid @RequestBody LeaveDecisionRequest request,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        return ApiResponse.success(service.reviewLeaveRequest(id, cinemaId, request.status(),
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }
}
