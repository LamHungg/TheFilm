package vn.thefilm.backend.controller;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vn.thefilm.backend.dto.AdminGovernanceDtos.AuditLogDto;
import vn.thefilm.backend.dto.AdminGovernanceDtos.ChangeRequestDto;
import vn.thefilm.backend.dto.AdminGovernanceDtos.ReviewDecisionRequest;
import vn.thefilm.backend.dto.ApiResponse;
import vn.thefilm.backend.security.TheFilmUserPrincipal;
import vn.thefilm.backend.service.AdminActionContext;
import vn.thefilm.backend.service.impl.AdminGovernanceService;

@RestController
@Validated
@RequestMapping("/api/v1/admin/governance")
@PreAuthorize("hasRole('CHAIN_ADMIN')")
public class AdminGovernanceController {
    private final AdminGovernanceService governance;

    public AdminGovernanceController(AdminGovernanceService governance) {
        this.governance = governance;
    }

    @GetMapping("/change-requests")
    public ApiResponse<List<ChangeRequestDto>> listChangeRequests(@RequestParam(required = false) String status) {
        return ApiResponse.success(governance.listChangeRequests(status));
    }

    @GetMapping("/my-requests")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ChangeRequestDto>> myChangeRequests(@AuthenticationPrincipal TheFilmUserPrincipal principal) {
        return ApiResponse.success(governance.listMyChangeRequests(principal == null ? null : principal.appUserId()));
    }

    @PostMapping("/change-requests/{id}/approve")
    public ApiResponse<ChangeRequestDto> approve(
            @PathVariable @Positive Long id,
            @Valid @RequestBody(required = false) ReviewDecisionRequest request,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId,
            HttpServletRequest http) {
        String note = request == null ? null : request.note();
        return ApiResponse.success(governance.approveChangeRequest(id, note, principal,
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }

    @PostMapping("/change-requests/{id}/reject")
    public ApiResponse<ChangeRequestDto> reject(
            @PathVariable @Positive Long id,
            @Valid @RequestBody(required = false) ReviewDecisionRequest request,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId,
            HttpServletRequest http) {
        String note = request == null ? null : request.note();
        return ApiResponse.success(governance.rejectChangeRequest(id, note, principal,
                AdminActionContext.of(principal, traceId, http.getRemoteAddr())));
    }

    @GetMapping("/audit-logs")
    public ApiResponse<List<AuditLogDto>> listAuditLogs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String actionCode,
            @RequestParam(required = false) String objectType,
            @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.success(governance.listAuditLogs(keyword, actionCode, objectType, limit));
    }
}
