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
import vn.thefilm.backend.dto.ApiResponse;
import vn.thefilm.backend.dto.WorkforceDtos.*;
import vn.thefilm.backend.security.TheFilmUserPrincipal;
import vn.thefilm.backend.service.*;
import vn.thefilm.backend.service.impl.AdminGovernanceService;
import vn.thefilm.backend.service.impl.AdminGovernanceService.HrCatalogSavePayload;

@RestController @Validated @RequestMapping("/api/v1/admin/hr/{kind:departments|job-positions}")
@PreAuthorize("@adminModuleAccess.canAccess(authentication, 'STAFF')")
public class AdminHrCatalogController {
    private final WorkforceService service;
    private final AdminGovernanceService governance;
    public AdminHrCatalogController(WorkforceService service, AdminGovernanceService governance) {
        this.service=service; this.governance=governance;
    }
    @GetMapping
    public ApiResponse<List<CatalogDto>> list(@PathVariable String kind,@RequestParam @Positive Long chainId) { return ApiResponse.success(service.catalog(kind,chainId)); }
    @PostMapping
    public ResponseEntity<ApiResponse<?>> create(@PathVariable String kind,@Valid @RequestBody CatalogRequest r,
            org.springframework.security.core.Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal p,@RequestHeader(value="X-Request-Id",required=false) String trace,HttpServletRequest http) {
        AdminActionContext ctx = AdminActionContext.of(p,trace,http.getRemoteAddr());
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "STAFF", "HR_CATALOG_SAVE", null, null, null,
                    "Thêm danh mục " + kind + ": " + r.name() + " (" + r.code() + ")",
                    new HrCatalogSavePayload(kind, r), p, ctx)));
        }
        return ResponseEntity.ok(ApiResponse.success(service.saveCatalog(kind,null,r,ctx)));
    }
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<?>> update(@PathVariable String kind,@PathVariable @Positive Long id,@Valid @RequestBody CatalogRequest r,
            org.springframework.security.core.Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal p,@RequestHeader(value="X-Request-Id",required=false) String trace,HttpServletRequest http) {
        AdminActionContext ctx = AdminActionContext.of(p,trace,http.getRemoteAddr());
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "STAFF", "HR_CATALOG_SAVE", id, null, null,
                    "Cập nhật danh mục " + kind + " #" + id + ": " + r.name(),
                    new HrCatalogSavePayload(kind, r), p, ctx)));
        }
        return ResponseEntity.ok(ApiResponse.success(service.saveCatalog(kind,id,r,ctx)));
    }
}
