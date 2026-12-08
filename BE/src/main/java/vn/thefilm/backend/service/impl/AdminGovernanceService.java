package vn.thefilm.backend.service.impl;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import vn.thefilm.backend.dto.AdminCatalogDtos.*;
import vn.thefilm.backend.dto.AdminFnbDtos.*;
import vn.thefilm.backend.dto.AdminGovernanceDtos.*;
import vn.thefilm.backend.dto.WorkforceDtos.*;
import vn.thefilm.backend.entity.AdminChangeRequestEntity;
import vn.thefilm.backend.enums.ActiveStatus;
import vn.thefilm.backend.exception.ResourceNotFoundException;
import vn.thefilm.backend.repository.AdminChangeRequestRepository;
import vn.thefilm.backend.security.TheFilmUserPrincipal;
import vn.thefilm.backend.service.AdminActionContext;
import vn.thefilm.backend.service.AdminFnbService;
import vn.thefilm.backend.service.AdminRoomService;
import vn.thefilm.backend.service.WorkforceService;

@Service
public class AdminGovernanceService {
    private static final Logger log = LoggerFactory.getLogger(AdminGovernanceService.class);
    private static final DateTimeFormatter VN_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    public record HrCatalogSavePayload(String kind, CatalogRequest request) { }

    private final AdminChangeRequestRepository changeRequests;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final JavaMailSender mailSender;
    private final AdminAudit audit;
    private final AdminFnbService fnbService;
    private final AdminRoomService roomService;
    private final WorkforceService workforceService;
    private final String fromAddress;
    private final String frontendUrl;

    public AdminGovernanceService(
            AdminChangeRequestRepository changeRequests,
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            JavaMailSender mailSender,
            AdminAudit audit,
            AdminFnbService fnbService,
            AdminRoomService roomService,
            WorkforceService workforceService,
            @Value("${app.mail.from:no-reply@thefilm.vn}") String fromAddress,
            @Value("${app.frontend.base-url:http://localhost:4200}") String frontendUrl) {
        this.changeRequests = changeRequests;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.mailSender = mailSender;
        this.audit = audit;
        this.fnbService = fnbService;
        this.roomService = roomService;
        this.workforceService = workforceService;
        this.fromAddress = fromAddress;
        this.frontendUrl = frontendUrl;
    }

    public boolean isChainAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CHAIN_ADMIN".equals(a.getAuthority()));
    }

    @Transactional
    public PendingApprovalResponse submitChangeRequest(
            String moduleCode,
            String actionCode,
            Long targetId,
            Long secondaryId,
            Long cinemaId,
            String summary,
            Object payload,
            TheFilmUserPrincipal principal,
            AdminActionContext ctx) {
        String json = serialize(payload);
        Long userId = principal != null ? principal.appUserId() : ctx.actorUserId();
        String name = principal != null ? principal.displayName() : "Nhân viên";
        String email = principal != null ? principal.email() : "";
        AdminChangeRequestEntity saved = changeRequests.saveAndFlush(new AdminChangeRequestEntity(
                moduleCode, actionCode, targetId, secondaryId, cinemaId, summary, json, userId, name, email));
        audit.record(ctx, "CHANGE_REQUEST_SUBMITTED", "ADMIN_CHANGE_REQUEST", saved.getChangeRequestId(),
                Map.of(), Map.of("moduleCode", moduleCode, "actionCode", actionCode, "summary", summary));
        notifyChainAdminsAsync(saved);
        return new PendingApprovalResponse(true, saved.getChangeRequestId(),
                "Yêu cầu #" + saved.getChangeRequestId() + " (" + summary + ") đã được gửi tới Quản trị chuỗi để kiểm duyệt và áp dụng.");
    }

    @Transactional(readOnly = true)
    public List<ChangeRequestDto> listChangeRequests(String status) {
        List<AdminChangeRequestEntity> rows = (status == null || status.isBlank())
                ? changeRequests.findTop100ByOrderByCreatedAtDesc()
                : changeRequests.findTop100ByStatusOrderByCreatedAtDesc(status.trim().toUpperCase());
        return rows.stream().map(this::toDto).toList();
    }

    @Transactional
    public ChangeRequestDto approveChangeRequest(Long id, String note, TheFilmUserPrincipal principal, AdminActionContext ctx) {
        AdminChangeRequestEntity cr = changeRequests.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu kiểm duyệt."));
        if (!"PENDING".equals(cr.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Yêu cầu này đã được xử lý trước đó.");
        }
        String result = applyAction(cr, ctx);
        String reviewerName = principal != null ? principal.displayName() : "Quản trị chuỗi";
        cr.approve(principal != null ? principal.appUserId() : ctx.actorUserId(), reviewerName, trimOrNull(note), result);
        changeRequests.saveAndFlush(cr);
        audit.record(ctx, "CHANGE_REQUEST_APPROVED", "ADMIN_CHANGE_REQUEST", id,
                Map.of("status", "PENDING"), Map.of("status", "APPROVED", "appliedResult", result));
        notifyRequesterAsync(cr);
        return toDto(cr);
    }

    @Transactional
    public ChangeRequestDto rejectChangeRequest(Long id, String note, TheFilmUserPrincipal principal, AdminActionContext ctx) {
        AdminChangeRequestEntity cr = changeRequests.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu kiểm duyệt."));
        if (!"PENDING".equals(cr.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Yêu cầu này đã được xử lý trước đó.");
        }
        String reviewerName = principal != null ? principal.displayName() : "Quản trị chuỗi";
        cr.reject(principal != null ? principal.appUserId() : ctx.actorUserId(), reviewerName, trimOrNull(note));
        changeRequests.saveAndFlush(cr);
        audit.record(ctx, "CHANGE_REQUEST_REJECTED", "ADMIN_CHANGE_REQUEST", id,
                Map.of("status", "PENDING"), Map.of("status", "REJECTED", "note", note == null ? "" : note));
        notifyRequesterAsync(cr);
        return toDto(cr);
    }

    @Transactional(readOnly = true)
    public List<ChangeRequestDto> listMyChangeRequests(Long userId) {
        if (userId == null) return List.of();
        return changeRequests.findTop20ByRequestedByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AuditLogDto> listAuditLogs(String keyword, String actionCode, String objectType, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        int fetchLimit = hasKeyword ? 500 : safeLimit;
        StringBuilder sql = new StringBuilder("""
                SELECT a.audit_event_id, a.actor_user_id,
                       COALESCE(sa.display_name, e.full_name, u.display_name) AS display_name,
                       COALESCE(sa.login_email, e.email, u.email) AS email,
                       a.cinema_id, c.cinema_name, a.action_code, a.object_type, a.object_id,
                       a.before_data, a.after_data, a.source_ip, a.occurred_at
                FROM audit_event a
                LEFT JOIN app_user u ON u.app_user_id = a.actor_user_id
                LEFT JOIN staff_account sa ON sa.staff_account_id = a.actor_user_id
                LEFT JOIN employee e ON e.app_user_id = a.actor_user_id
                LEFT JOIN cinema c ON c.cinema_id = a.cinema_id
                WHERE 1 = 1
                """);
        java.util.ArrayList<Object> args = new java.util.ArrayList<>();
        if (actionCode != null && !actionCode.isBlank()) {
            sql.append(" AND UPPER(a.action_code) LIKE ? ");
            args.add("%" + actionCode.trim().toUpperCase() + "%");
        }
        if (objectType != null && !objectType.isBlank()) {
            sql.append(" AND UPPER(a.object_type) LIKE ? ");
            args.add("%" + objectType.trim().toUpperCase() + "%");
        }
        sql.append(" ORDER BY a.occurred_at DESC, a.audit_event_id DESC FETCH FIRST ? ROWS ONLY ");
        args.add(fetchLimit);
        List<AuditLogDto> rows = jdbc.query(sql.toString(), (rs, i) -> new AuditLogDto(
                rs.getLong("audit_event_id"),
                rs.getObject("actor_user_id") == null ? null : rs.getLong("actor_user_id"),
                repairMojibake(rs.getString("display_name")),
                rs.getString("email"),
                rs.getObject("cinema_id") == null ? null : rs.getLong("cinema_id"),
                rs.getString("cinema_name"),
                rs.getString("action_code"),
                rs.getString("object_type"),
                rs.getString("object_id"),
                rs.getString("before_data"),
                rs.getString("after_data"),
                rs.getString("source_ip"),
                rs.getObject("occurred_at", OffsetDateTime.class)
        ), args.toArray());
        if (!hasKeyword) {
            return rows;
        }
        String[] tokens = normalizeSearch(keyword).split(" ");
        return rows.stream()
                .filter(row -> matchesAllTokens(row, tokens))
                .limit(safeLimit)
                .toList();
    }

    private static boolean matchesAllTokens(AuditLogDto row, String[] tokens) {
        String haystack = normalizeSearch(String.join(" ",
                safeStr(row.actorName()),
                safeStr(row.actorEmail()),
                safeStr(row.cinemaName()),
                safeStr(row.actionCode()),
                safeStr(row.objectType()),
                safeStr(row.objectId()),
                safeStr(row.beforeData()),
                safeStr(row.afterData())));
        for (String token : tokens) {
            if (!token.isEmpty() && !haystack.contains(token)) {
                return false;
            }
        }
        return true;
    }

    private static String safeStr(String value) {
        return value == null ? "" : value;
    }

    private static String normalizeSearch(String input) {
        if (input == null) return "";
        String nfd = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
        return nfd.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private String applyAction(AdminChangeRequestEntity cr, AdminActionContext ctx) {
        return switch (cr.getActionCode()) {
            case "FNB_PRODUCT_CREATE" -> {
                var dto = deserialize(cr.getPayloadJson(), ProductCreateRequest.class);
                var created = fnbService.createProduct(cr.getTargetId(), dto, ctx);
                yield "Đã tạo sản phẩm F&B #" + created.productId() + " (" + created.productName() + ")";
            }
            case "FNB_PRODUCT_UPDATE" -> {
                var dto = deserialize(cr.getPayloadJson(), ProductUpdateRequest.class);
                var updated = fnbService.updateProduct(cr.getTargetId(), cr.getSecondaryId(), dto, ctx);
                yield "Đã cập nhật sản phẩm F&B #" + updated.productId() + " (" + updated.productName() + ")";
            }
            case "FNB_INVENTORY_MOVEMENT" -> {
                var dto = deserialize(cr.getPayloadJson(), InventoryMovementRequest.class);
                var mv = fnbService.postInventoryMovement(cr.getTargetId(), cr.getSecondaryId(), dto, ctx);
                yield "Đã ghi nhận biến động kho " + mv.transactionNumber();
            }
            case "ROOM_TYPE_CREATE" -> {
                var dto = deserialize(cr.getPayloadJson(), RoomTypeRequest.class);
                var created = roomService.createRoomType(cr.getTargetId(), dto, ctx);
                yield "Đã tạo loại phòng " + created.typeName();
            }
            case "ROOM_TYPE_STATUS" -> {
                var dto = deserialize(cr.getPayloadJson(), TypeStatusRequest.class);
                var updated = roomService.changeRoomTypeStatus(cr.getTargetId(), ActiveStatus.valueOf(dto.status()), ctx);
                yield "Đã đổi trạng thái loại phòng " + updated.typeName();
            }
            case "SEAT_TYPE_CREATE" -> {
                var dto = deserialize(cr.getPayloadJson(), TypeRequest.class);
                var created = roomService.createSeatType(dto, ctx);
                yield "Đã tạo loại ghế " + created.typeName();
            }
            case "SEAT_TYPE_STATUS" -> {
                var dto = deserialize(cr.getPayloadJson(), TypeStatusRequest.class);
                var updated = roomService.changeSeatTypeStatus(cr.getTargetId(), ActiveStatus.valueOf(dto.status()), ctx);
                yield "Đã đổi trạng thái loại ghế " + updated.typeName();
            }
            case "ROOM_CREATE" -> {
                var dto = deserialize(cr.getPayloadJson(), RoomCreateRequest.class);
                var created = roomService.createRoom(cr.getTargetId(), dto, ctx);
                yield "Đã tạo phòng chiếu " + created.roomName();
            }
            case "ROOM_STATUS" -> {
                var dto = deserialize(cr.getPayloadJson(), RoomStatusRequest.class);
                var updated = roomService.changeRoomStatus(cr.getTargetId(), dto.status(), ctx);
                yield "Đã đổi trạng thái phòng " + updated.roomName();
            }
            case "ROOM_LAYOUT_CREATE" -> {
                var dto = deserialize(cr.getPayloadJson(), LayoutCreateRequest.class);
                var created = roomService.createLayout(cr.getTargetId(), dto, ctx);
                yield "Đã tạo sơ đồ ghế v" + created.versionNo();
            }
            case "ROOM_LAYOUT_ACTIVATE_NEW" -> {
                var dto = deserialize(cr.getPayloadJson(), LayoutCreateRequest.class);
                var created = roomService.createAndActivateLayout(cr.getTargetId(), dto, ctx);
                yield "Đã tạo & kích hoạt sơ đồ ghế v" + created.versionNo();
            }
            case "ROOM_LAYOUT_ALIGNMENT" -> {
                var dto = deserialize(cr.getPayloadJson(), LayoutAlignmentRequest.class);
                var created = roomService.createAlignedRevision(cr.getTargetId(), dto, ctx);
                yield "Đã căn chỉnh sơ đồ ghế v" + created.versionNo();
            }
            case "ROOM_LAYOUT_ACTIVATE" -> {
                var activated = roomService.activateLayout(cr.getTargetId(), ctx);
                yield "Đã kích hoạt sơ đồ ghế v" + activated.versionNo();
            }
            case "SEAT_UPDATE" -> {
                var dto = deserialize(cr.getPayloadJson(), SeatUpdateRequest.class);
                var updated = roomService.updateSeat(cr.getTargetId(), dto, ctx);
                yield "Đã cập nhật ghế " + updated.seatLabel();
            }
            case "SEAT_MAINTENANCE_ADD" -> {
                var dto = deserialize(cr.getPayloadJson(), MaintenanceRequest.class);
                var m = roomService.addMaintenance(cr.getTargetId(), dto, ctx);
                yield "Đã đánh dấu bảo trì ghế #" + m.seatMaintenanceId();
            }
            case "SEAT_MAINTENANCE_RESOLVE" -> {
                var m = roomService.resolveMaintenance(cr.getTargetId(), ctx);
                yield "Đã hoàn tất bảo trì ghế #" + m.seatMaintenanceId();
            }
            case "EMPLOYEE_CREATE" -> {
                var dto = deserialize(cr.getPayloadJson(), EmployeeRequest.class);
                var created = workforceService.create(dto, ctx, true);
                yield "Đã tạo hồ sơ nhân viên " + created.fullName() + " (" + created.employeeCode() + ")";
            }
            case "EMPLOYEE_UPDATE" -> {
                var dto = deserialize(cr.getPayloadJson(), EmployeeRequest.class);
                var updated = workforceService.update(cr.getTargetId(), dto, ctx);
                yield "Đã cập nhật hồ sơ nhân viên " + updated.fullName();
            }
            case "EMPLOYEE_PROVISION_ACCOUNT" -> {
                var dto = deserialize(cr.getPayloadJson(), ProvisionAccountRequest.class);
                var updated = workforceService.provisionAccount(cr.getTargetId(), dto, ctx, true);
                yield "Đã cấp tài khoản đăng nhập cho " + updated.fullName();
            }
            case "HR_CATALOG_SAVE" -> {
                var dto = deserialize(cr.getPayloadJson(), HrCatalogSavePayload.class);
                var saved = workforceService.saveCatalog(dto.kind(), cr.getTargetId(), dto.request(), ctx);
                yield "Đã lưu danh mục " + saved.name();
            }
            default -> throw new IllegalArgumentException("Không hỗ trợ áp dụng loại yêu cầu: " + cr.getActionCode());
        };
    }

    private void notifyChainAdminsAsync(AdminChangeRequestEntity cr) {
        List<String> adminEmails;
        try {
            adminEmails = jdbc.queryForList("""
                    SELECT DISTINCT sa.login_email
                    FROM staff_account sa
                    JOIN staff_account_role sar ON sar.staff_account_id = sa.staff_account_id
                    WHERE sar.role_code = 'CHAIN_ADMIN'
                      AND sa.account_status = 'ACTIVE'
                      AND sa.login_email IS NOT NULL
                    """, String.class);
        } catch (Exception ex) {
            log.warn("Khong truy van duoc danh sach email CHAIN_ADMIN: {}", ex.getMessage());
            return;
        }
        if (adminEmails.isEmpty()) {
            log.info("Khong tim thay email CHAIN_ADMIN de gui thong bao yeu cau #{}", cr.getChangeRequestId());
            return;
        }
        CompletableFuture.runAsync(() -> {
            for (String to : adminEmails) {
                try {
                    SimpleMailMessage mail = new SimpleMailMessage();
                    mail.setFrom(fromAddress);
                    mail.setTo(to);
                    mail.setSubject("[THEFILM Admin] Yêu cầu chờ duyệt #" + cr.getChangeRequestId() + " - " + cr.getModuleCode());
                    mail.setText(
                            "Xin chào Quản trị chuỗi,\n\n"
                            + "Có một thao tác từ nhân viên đang chờ bạn kiểm duyệt & áp dụng:\n"
                            + "- Mã yêu cầu: #" + cr.getChangeRequestId() + "\n"
                            + "- Phân hệ: " + cr.getModuleCode() + " (" + cr.getActionCode() + ")\n"
                            + "- Nội dung: " + cr.getSummary() + "\n"
                            + "- Người thực hiện: " + (cr.getRequestedByName() != null ? cr.getRequestedByName() : "Nhân viên")
                            + (cr.getRequestedByEmail() != null && !cr.getRequestedByEmail().isBlank()
                                    ? " (" + cr.getRequestedByEmail() + ")" : "") + "\n"
                            + "- Thời gian: " + VN_TIME.format(cr.getCreatedAt()) + "\n\n"
                            + "Vui lòng truy cập màn hình Kiểm duyệt & Nhật ký tại:\n"
                            + frontendUrl + "/admin/system\n\n"
                            + "Trân trọng,\nHệ thống THEFILM"
                    );
                    mailSender.send(mail);
                } catch (Exception ex) {
                    log.warn("Khong gui duoc email thong bao kiem duyet toi {}: {}", to, ex.getMessage());
                }
            }
        });
    }

    private void notifyRequesterAsync(AdminChangeRequestEntity cr) {
        String to = cr.getRequestedByEmail();
        if (to == null || to.isBlank()) {
            return;
        }
        boolean approved = "APPROVED".equals(cr.getStatus());
        String statusText = approved ? "ĐÃ ĐƯỢC DUYỆT & ÁP DỤNG" : "ĐÃ BỊ TỪ CHỐI";
        CompletableFuture.runAsync(() -> {
            try {
                SimpleMailMessage mail = new SimpleMailMessage();
                mail.setFrom(fromAddress);
                mail.setTo(to);
                mail.setSubject("[THEFILM Admin] Yêu cầu #" + cr.getChangeRequestId() + " " + statusText);
                mail.setText(
                        "Xin chào " + (cr.getRequestedByName() != null ? cr.getRequestedByName() : "bạn") + ",\n\n"
                        + "Yêu cầu thao tác của bạn đã được Quản trị chuỗi xử lý:\n"
                        + "- Mã yêu cầu: #" + cr.getChangeRequestId() + "\n"
                        + "- Nội dung: " + cr.getSummary() + "\n"
                        + "- Trạng thái: " + statusText + "\n"
                        + "- Người duyệt: " + (cr.getReviewedByName() != null ? cr.getReviewedByName() : "Quản trị chuỗi") + "\n"
                        + (approved && cr.getAppliedResult() != null ? "- Kết quả: " + cr.getAppliedResult() + "\n" : "")
                        + (cr.getReviewNote() != null && !cr.getReviewNote().isBlank() ? "- Ghi chú: " + cr.getReviewNote() + "\n" : "")
                        + "- Thời gian xử lý: " + (cr.getReviewedAt() != null ? VN_TIME.format(cr.getReviewedAt()) : "") + "\n\n"
                        + "Bạn có thể đăng nhập cổng nội bộ để kiểm tra:\n"
                        + frontendUrl + "/admin/overview\n\n"
                        + "Trân trọng,\nHệ thống THEFILM"
                );
                mailSender.send(mail);
            } catch (Exception ex) {
                log.warn("Khong gui duoc email ket qua kiem duyet toi {}: {}", to, ex.getMessage());
            }
        });
    }

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể lưu dữ liệu yêu cầu kiểm duyệt.", ex);
        }
    }

    private <T> T deserialize(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể đọc dữ liệu yêu cầu kiểm duyệt.", ex);
        }
    }

    private static String repairMojibake(String value) {
        if (value == null || value.isBlank()) return value;
        if (!value.contains("Ã") && !value.contains("Â") && !value.contains("á»")
                && !value.contains("áº") && !value.contains("Ä")) {
            return value;
        }
        String normalized = value.replace("Ã ", "Ã\u00A0");
        try {
            var cp1252Encoder = Charset.forName("windows-1252").newEncoder();
            byte[] out = new byte[normalized.length()];
            for (int i = 0; i < normalized.length(); i++) {
                char c = normalized.charAt(i);
                if (c <= 0xFF) {
                    out[i] = (byte) c;
                } else if (cp1252Encoder.canEncode(c)) {
                    out[i] = String.valueOf(c).getBytes(Charset.forName("windows-1252"))[0];
                } else {
                    return value;
                }
            }
            String decoded = new String(out, StandardCharsets.UTF_8);
            return decoded.indexOf('\uFFFD') >= 0 ? value : decoded;
        } catch (Exception ignored) {
            return value;
        }
    }

    private static String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ChangeRequestDto toDto(AdminChangeRequestEntity e) {
        return new ChangeRequestDto(
                e.getChangeRequestId(), e.getModuleCode(), e.getActionCode(), e.getTargetId(),
                e.getSecondaryId(), e.getCinemaId(), e.getSummary(), e.getPayloadJson(), e.getStatus(),
                e.getRequestedByUserId(), e.getRequestedByName(), e.getRequestedByEmail(),
                e.getReviewedByName(), e.getReviewNote(), e.getAppliedResult(),
                e.getCreatedAt(), e.getReviewedAt());
    }
}
