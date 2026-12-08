package vn.thefilm.backend.controller;

import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

import vn.thefilm.backend.dto.AdminOverviewDtos.OverviewDto;
import vn.thefilm.backend.dto.AdminOrgDtos.CinemaAdminDto;
import vn.thefilm.backend.dto.ApiResponse;
import vn.thefilm.backend.security.AdminCinemaAccess;
import vn.thefilm.backend.security.AdminScopeGuard;
import vn.thefilm.backend.service.AdminOrgService;
import vn.thefilm.backend.service.AdminOverviewService;

@RestController
@Validated
@RequestMapping("/api/v1/admin/overview")
@PreAuthorize("@adminModuleAccess.canAccess(authentication, 'OVERVIEW')")
public class AdminOverviewController {
    private final AdminOverviewService service;
    private final AdminScopeGuard scopeGuard;
    private final AdminCinemaAccess cinemaAccess;
    private final AdminOrgService orgService;

    public AdminOverviewController(AdminOverviewService service, AdminScopeGuard scopeGuard,
            AdminCinemaAccess cinemaAccess, AdminOrgService orgService) {
        this.service = service;
        this.scopeGuard = scopeGuard;
        this.cinemaAccess = cinemaAccess;
        this.orgService = orgService;
    }

    @GetMapping("/cinemas")
    public ApiResponse<List<CinemaAdminDto>> cinemas(Authentication authentication) {
        var allowed = cinemaAccess.allowed(authentication, null);
        return ApiResponse.success(orgService.listCinemas().stream()
                .filter(cinema -> "ACTIVE".equals(cinema.status().name()))
                .filter(cinema -> allowed == null || allowed.contains(cinema.cinemaId()))
                .toList());
    }

    @GetMapping
    public ApiResponse<OverviewDto> overview(Authentication authentication,
            @RequestParam @Positive Long cinemaId) {
        scopeGuard.forCinema(authentication, cinemaId);
        return ApiResponse.success(service.overview(cinemaId));
    }
}
