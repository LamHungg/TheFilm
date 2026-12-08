package vn.thefilm.backend.controller;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vn.thefilm.backend.dto.AdminCatalogDtos.LayoutCreateRequest;
import vn.thefilm.backend.dto.AdminCatalogDtos.LayoutAlignmentRequest;
import vn.thefilm.backend.dto.AdminCatalogDtos.LayoutDto;
import vn.thefilm.backend.dto.AdminCatalogDtos.MaintenanceDto;
import vn.thefilm.backend.dto.AdminCatalogDtos.MaintenanceRequest;
import vn.thefilm.backend.dto.AdminCatalogDtos.RoomAdminDto;
import vn.thefilm.backend.dto.AdminCatalogDtos.RoomCreateRequest;
import vn.thefilm.backend.dto.AdminCatalogDtos.RoomSeatDto;
import vn.thefilm.backend.dto.AdminCatalogDtos.RoomStatusRequest;
import vn.thefilm.backend.dto.AdminCatalogDtos.SeatUpdateRequest;
import vn.thefilm.backend.dto.AdminCatalogDtos.TypeDto;
import vn.thefilm.backend.dto.AdminCatalogDtos.TypeRequest;
import vn.thefilm.backend.dto.AdminCatalogDtos.RoomTypeRequest;
import vn.thefilm.backend.dto.AdminCatalogDtos.TypeStatusRequest;
import vn.thefilm.backend.dto.ApiResponse;
import vn.thefilm.backend.enums.ActiveStatus;
import vn.thefilm.backend.security.AdminScopeGuard;
import vn.thefilm.backend.security.TheFilmUserPrincipal;
import vn.thefilm.backend.service.AdminActionContext;
import vn.thefilm.backend.service.AdminRoomService;
import vn.thefilm.backend.service.impl.AdminGovernanceService;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("@adminModuleAccess.canAccess(authentication, 'ROOMS')")
public class AdminRoomController {

    private final AdminRoomService roomService;
    private final AdminScopeGuard guard;
    private final AdminGovernanceService governance;

    public AdminRoomController(AdminRoomService roomService, AdminScopeGuard guard, AdminGovernanceService governance) {
        this.roomService = roomService;
        this.guard = guard;
        this.governance = governance;
    }

    // ---- loai phong, loai ghe (ghi chi CHAIN_ADMIN) ----

    @GetMapping("/cinemas/{cinemaId}/room-types")
    public ApiResponse<List<TypeDto>> listRoomTypes(@PathVariable("cinemaId") Long cinemaId,
            Authentication authentication) {
        guard.forCinema(authentication, cinemaId);
        return ApiResponse.success(roomService.listRoomTypes(cinemaId));
    }

    @PostMapping("/cinemas/{cinemaId}/room-types")
    @PreAuthorize("@adminModuleAccess.canAccess(authentication, 'ROOMS')")
    public ResponseEntity<ApiResponse<?>> createRoomType(@PathVariable("cinemaId") Long cinemaId,
            @Valid @RequestBody RoomTypeRequest request, Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forCinema(authentication, cinemaId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "ROOM_TYPE_CREATE", cinemaId, null, cinemaId,
                    "Thêm loại phòng: " + request.typeName(), request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.createRoomType(cinemaId, request, c)));
    }

    @PatchMapping("/room-types/{id}/status")
    @PreAuthorize("@adminModuleAccess.canAccess(authentication, 'ROOMS')")
    public ResponseEntity<ApiResponse<?>> changeRoomTypeStatus(@PathVariable("id") Long id,
            @Valid @RequestBody TypeStatusRequest request,
            Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forRoomType(authentication, id);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "ROOM_TYPE_STATUS", id, null, null,
                    "Đổi trạng thái loại phòng #" + id + " -> " + request.status(), request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.changeRoomTypeStatus(id, ActiveStatus.valueOf(request.status()), c)));
    }

    @GetMapping("/seat-types")
    public ApiResponse<List<TypeDto>> listSeatTypes() {
        return ApiResponse.success(roomService.listSeatTypes());
    }

    @PostMapping("/seat-types")
    @PreAuthorize("@adminModuleAccess.canAccess(authentication, 'ROOMS')")
    public ResponseEntity<ApiResponse<?>> createSeatType(@Valid @RequestBody TypeRequest request,
            Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "SEAT_TYPE_CREATE", null, null, null,
                    "Thêm loại ghế: " + request.typeName(), request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.createSeatType(request, c)));
    }

    @PatchMapping("/seat-types/{id}/status")
    @PreAuthorize("@adminModuleAccess.canAccess(authentication, 'ROOMS')")
    public ResponseEntity<ApiResponse<?>> changeSeatTypeStatus(@PathVariable("id") Long id,
            @Valid @RequestBody TypeStatusRequest request,
            Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "SEAT_TYPE_STATUS", id, null, null,
                    "Đổi trạng thái loại ghế #" + id + " -> " + request.status(), request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.changeSeatTypeStatus(id, ActiveStatus.valueOf(request.status()), c)));
    }

    // ---- phong chieu ----

    @GetMapping("/cinemas/{cinemaId}/rooms")
    public ApiResponse<List<RoomAdminDto>> listRooms(@PathVariable("cinemaId") Long cinemaId,
            Authentication authentication) {
        guard.forCinema(authentication, cinemaId);
        return ApiResponse.success(roomService.listRooms(cinemaId));
    }

    @PostMapping("/cinemas/{cinemaId}/rooms")
    public ResponseEntity<ApiResponse<?>> createRoom(@PathVariable("cinemaId") Long cinemaId,
            @Valid @RequestBody RoomCreateRequest request, Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forCinema(authentication, cinemaId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "ROOM_CREATE", cinemaId, null, cinemaId,
                    "Tạo phòng chiếu mới: " + request.roomName() + " (" + request.roomCode() + ")", request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.createRoom(cinemaId, request, c)));
    }

    @PatchMapping("/rooms/{roomId}/status")
    public ResponseEntity<ApiResponse<?>> changeRoomStatus(@PathVariable("roomId") Long roomId,
            @Valid @RequestBody RoomStatusRequest request, Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forRoom(authentication, roomId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "ROOM_STATUS", roomId, null, null,
                    "Đổi trạng thái phòng #" + roomId + " -> " + request.status(), request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.changeRoomStatus(roomId, request.status(), c)));
    }

    // ---- so do ghe ----

    @GetMapping("/rooms/{roomId}/layouts")
    public ApiResponse<List<LayoutDto>> listLayouts(@PathVariable("roomId") Long roomId,
            Authentication authentication) {
        guard.forRoom(authentication, roomId);
        return ApiResponse.success(roomService.listLayouts(roomId));
    }

    @PostMapping("/rooms/{roomId}/layouts")
    public ResponseEntity<ApiResponse<?>> createLayout(@PathVariable("roomId") Long roomId,
            @Valid @RequestBody LayoutCreateRequest request, Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forRoom(authentication, roomId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "ROOM_LAYOUT_CREATE", roomId, null, null,
                    "Tạo sơ đồ ghế mới cho phòng #" + roomId, request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.createLayout(roomId, request, c)));
    }

    @PostMapping("/rooms/{roomId}/layouts/activate")
    public ResponseEntity<ApiResponse<?>> createAndActivateLayout(@PathVariable("roomId") Long roomId,
            @Valid @RequestBody LayoutCreateRequest request, Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forRoom(authentication, roomId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "ROOM_LAYOUT_ACTIVATE_NEW", roomId, null, null,
                    "Tạo & kích hoạt sơ đồ ghế phòng #" + roomId, request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.createAndActivateLayout(roomId, request, c)));
    }

    @PostMapping("/rooms/{roomId}/layouts/alignment")
    public ResponseEntity<ApiResponse<?>> createAlignedRevision(@PathVariable("roomId") Long roomId,
            @Valid @RequestBody LayoutAlignmentRequest request, Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forRoom(authentication, roomId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "ROOM_LAYOUT_ALIGNMENT", roomId, null, null,
                    "Căn chỉnh lại sơ đồ ghế phòng #" + roomId, request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.createAlignedRevision(roomId, request, c)));
    }

    @PostMapping("/layouts/{layoutId}/activate")
    public ResponseEntity<ApiResponse<?>> activateLayout(@PathVariable("layoutId") Long layoutId,
            Authentication authentication, @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forLayout(authentication, layoutId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "ROOM_LAYOUT_ACTIVATE", layoutId, null, null,
                    "Kích hoạt sơ đồ ghế #" + layoutId, java.util.Map.of("layoutId", layoutId), principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.activateLayout(layoutId, c)));
    }

    @GetMapping("/layouts/{layoutId}/seats")
    public ApiResponse<List<RoomSeatDto>> listSeats(@PathVariable("layoutId") Long layoutId,
            Authentication authentication) {
        guard.forLayout(authentication, layoutId);
        return ApiResponse.success(roomService.listLayoutSeats(layoutId));
    }

    @PutMapping("/seats/{seatId}")
    public ResponseEntity<ApiResponse<?>> updateSeat(@PathVariable("seatId") Long seatId,
            @Valid @RequestBody SeatUpdateRequest request, Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forSeat(authentication, seatId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "SEAT_UPDATE", seatId, null, null,
                    "Cập nhật thuộc tính ghế #" + seatId, request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.updateSeat(seatId, request, c)));
    }

    // ---- bao tri ghe ----

    @GetMapping("/layouts/{layoutId}/maintenance")
    public ApiResponse<List<MaintenanceDto>> listMaintenance(@PathVariable("layoutId") Long layoutId,
            Authentication authentication) {
        guard.forLayout(authentication, layoutId);
        return ApiResponse.success(roomService.listMaintenance(layoutId));
    }

    @PostMapping("/seats/{seatId}/maintenance")
    public ResponseEntity<ApiResponse<?>> addMaintenance(@PathVariable("seatId") Long seatId,
            @Valid @RequestBody MaintenanceRequest request, Authentication authentication,
            @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forSeat(authentication, seatId);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "SEAT_MAINTENANCE_ADD", seatId, null, null,
                    "Báo bảo trì ghế #" + seatId + ": " + request.reason(), request, principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.addMaintenance(seatId, request, c)));
    }

    @PostMapping("/maintenance/{id}/resolve")
    public ResponseEntity<ApiResponse<?>> resolveMaintenance(@PathVariable("id") Long id,
            Authentication authentication, @AuthenticationPrincipal TheFilmUserPrincipal principal,
            @RequestHeader(value = "X-Request-Id", required = false) String traceId, HttpServletRequest http) {
        guard.forMaintenance(authentication, id);
        AdminActionContext c = ctx(principal, traceId, http);
        if (!governance.isChainAdmin(authentication)) {
            return ResponseEntity.accepted().body(ApiResponse.success(governance.submitChangeRequest(
                    "ROOMS", "SEAT_MAINTENANCE_RESOLVE", id, null, null,
                    "Hoàn tất bảo trì ghế #" + id, java.util.Map.of("maintenanceId", id), principal, c)));
        }
        return ResponseEntity.ok(ApiResponse.success(roomService.resolveMaintenance(id, c)));
    }

    private AdminActionContext ctx(TheFilmUserPrincipal principal, String traceId, HttpServletRequest http) {
        return AdminActionContext.of(principal, traceId, http.getRemoteAddr());
    }
}
