package vn.thefilm.backend.controller;
import java.util.List;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import vn.thefilm.backend.dto.*;
import vn.thefilm.backend.dto.WorkforceDtos.*;
import vn.thefilm.backend.enums.EmployeeStatus;
import vn.thefilm.backend.security.TheFilmUserPrincipal;
import vn.thefilm.backend.service.*;
import vn.thefilm.backend.service.impl.AdminGovernanceService;

@RestController @Validated @RequestMapping("/api/v1/admin/employees")
@PreAuthorize("@adminModuleAccess.canAccess(authentication, 'STAFF')")
public class AdminWorkforceController {
    private final WorkforceService workforce;
    private final EmployeeManagementService employees;
    private final AdminGovernanceService governance;
    public AdminWorkforceController(WorkforceService workforce, EmployeeManagementService employees, AdminGovernanceService governance) {
        this.workforce=workforce; this.employees=employees; this.governance=governance;
    }
    @GetMapping("/page")
    public ApiResponse<PageResponse<EmployeeDto>> search(@RequestParam(required=false) String keyword,
            @RequestParam(required=false) EmployeeStatus status,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) { return ApiResponse.success(workforce.search(keyword,status,page,size)); }
    @GetMapping("/{id}")
    public ApiResponse<EmployeeDetail> detail(@PathVariable @Positive Long id) { return ApiResponse.success(workforce.detail(id)); }
    @PostMapping
    public ResponseEntity<ApiResponse<?>> create(@Valid @RequestBody EmployeeRequest r,@AuthenticationPrincipal TheFilmUserPrincipal p,
            @RequestHeader(value="X-Request-Id",required=false) String trace,HttpServletRequest http,
            org.springframework.security.core.Authentication authentication) {
        boolean mayGrantChainAdmin = governance.isChainAdmin(authentication);
        AdminActionContext ctx = AdminActionContext.of(p,trace,http.getRemoteAddr());
        if (!mayGrantChainAdmin) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "STAFF", "EMPLOYEE_CREATE", null, null, r.cinemaId(),
                    "Thêm nhân viên mới: " + r.fullName() + " (" + r.employeeCode() + ")", r, p, ctx)));
        }
        return ResponseEntity.ok(ApiResponse.success(workforce.create(r,ctx,true)));
    }
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> update(@PathVariable @Positive Long id,@Valid @RequestBody EmployeeRequest r,
            @AuthenticationPrincipal TheFilmUserPrincipal p,@RequestHeader(value="X-Request-Id",required=false) String trace,
            HttpServletRequest http, org.springframework.security.core.Authentication authentication) {
        AdminActionContext ctx = AdminActionContext.of(p,trace,http.getRemoteAddr());
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "STAFF", "EMPLOYEE_UPDATE", id, null, r.cinemaId(),
                    "Cập nhật hồ sơ nhân viên #" + id + ": " + r.fullName(), r, p, ctx)));
        }
        return ResponseEntity.ok(ApiResponse.success(workforce.update(id,r,ctx)));
    }
    @PostMapping("/{id}/account")
    public ResponseEntity<ApiResponse<?>> provisionAccount(@PathVariable @Positive Long id,@Valid @RequestBody ProvisionAccountRequest r,
            @AuthenticationPrincipal TheFilmUserPrincipal p,@RequestHeader(value="X-Request-Id",required=false) String trace,
            HttpServletRequest http, org.springframework.security.core.Authentication authentication) {
        boolean mayGrantChainAdmin = governance.isChainAdmin(authentication);
        AdminActionContext ctx = AdminActionContext.of(p,trace,http.getRemoteAddr());
        if (!mayGrantChainAdmin) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "STAFF", "EMPLOYEE_PROVISION_ACCOUNT", id, null, null,
                    "Cấp tài khoản đăng nhập cho nhân viên #" + id + " (" + r.accountEmail() + ")", r, p, ctx)));
        }
        return ResponseEntity.ok(ApiResponse.success(workforce.provisionAccount(id,r,ctx,true)));
    }
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('CHAIN_ADMIN','HR')")
    public ApiResponse<EmployeeDto> status(@PathVariable @Positive Long id,@Valid @RequestBody StatusRequest r,
            @AuthenticationPrincipal TheFilmUserPrincipal p,@RequestHeader(value="X-Request-Id",required=false) String trace,HttpServletRequest http) {
        return ApiResponse.success(employees.updateEmployeeStatus(id,r.status(),r.reason(),p==null?null:p.appUserId(),trace,http.getRemoteAddr()));
    }
    @GetMapping("/{id}/assignments")
    public ApiResponse<List<AssignmentDto>> assignments(@PathVariable @Positive Long id) { return ApiResponse.success(workforce.assignments(id)); }
    @PostMapping("/{id}/assignments")
    public ApiResponse<AssignmentDto> assign(@PathVariable @Positive Long id,@Valid @RequestBody AssignmentRequest r,
            @AuthenticationPrincipal TheFilmUserPrincipal p,@RequestHeader(value="X-Request-Id",required=false) String trace,HttpServletRequest http) {
        return ApiResponse.success(workforce.assign(id,r,AdminActionContext.of(p,trace,http.getRemoteAddr())));
    }
    @PostMapping("/{id}/assignments/{assignmentId}/end")
    public ApiResponse<AssignmentDto> end(@PathVariable @Positive Long id,@PathVariable @Positive Long assignmentId,
            @Valid @RequestBody EndAssignmentRequest r,@AuthenticationPrincipal TheFilmUserPrincipal p,
            @RequestHeader(value="X-Request-Id",required=false) String trace,HttpServletRequest http) {
        return ApiResponse.success(workforce.endAssignment(id,assignmentId,r.validTo(),AdminActionContext.of(p,trace,http.getRemoteAddr())));
    }
}
