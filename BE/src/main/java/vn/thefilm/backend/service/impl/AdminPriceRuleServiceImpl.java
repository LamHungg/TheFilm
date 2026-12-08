package vn.thefilm.backend.service.impl;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import vn.thefilm.backend.dto.AdminCatalogDtos.PriceRuleDto;
import vn.thefilm.backend.dto.AdminCatalogDtos.PriceRuleRequest;
import vn.thefilm.backend.entity.PriceRuleEntity;
import vn.thefilm.backend.entity.CinemaEntity;
import vn.thefilm.backend.entity.RoomTypeEntity;
import vn.thefilm.backend.enums.ApprovalStatus;
import vn.thefilm.backend.exception.ResourceNotFoundException;
import vn.thefilm.backend.repository.CinemaRepository;
import vn.thefilm.backend.repository.FilmRepository;
import vn.thefilm.backend.repository.PriceRuleRepository;
import vn.thefilm.backend.repository.RoomTypeRepository;
import vn.thefilm.backend.repository.SeatTypeRepository;
import vn.thefilm.backend.service.AdminActionContext;
import vn.thefilm.backend.service.AdminPriceRuleService;

@Service
public class AdminPriceRuleServiceImpl implements AdminPriceRuleService {

    private static final Map<ApprovalStatus, Set<ApprovalStatus>> TRANSITIONS = Map.of(
            ApprovalStatus.DRAFT, Set.of(ApprovalStatus.PENDING, ApprovalStatus.APPROVED, ApprovalStatus.REJECTED),
            ApprovalStatus.PENDING, Set.of(ApprovalStatus.APPROVED, ApprovalStatus.REJECTED, ApprovalStatus.DRAFT),
            ApprovalStatus.APPROVED, Set.of(ApprovalStatus.RETIRED),
            ApprovalStatus.REJECTED, Set.of(ApprovalStatus.DRAFT),
            ApprovalStatus.RETIRED, Set.of());

    private final PriceRuleRepository priceRuleRepository;
    private final CinemaRepository cinemaRepository;
    private final RoomTypeRepository roomTypeRepository;
    private final SeatTypeRepository seatTypeRepository;
    private final FilmRepository filmRepository;
    private final AdminAudit audit;

    public AdminPriceRuleServiceImpl(PriceRuleRepository priceRuleRepository, CinemaRepository cinemaRepository,
            RoomTypeRepository roomTypeRepository, SeatTypeRepository seatTypeRepository,
            FilmRepository filmRepository, AdminAudit audit) {
        this.priceRuleRepository = priceRuleRepository;
        this.cinemaRepository = cinemaRepository;
        this.roomTypeRepository = roomTypeRepository;
        this.seatTypeRepository = seatTypeRepository;
        this.filmRepository = filmRepository;
        this.audit = audit;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PriceRuleDto> search(Long cinemaId, ApprovalStatus status) {
        return priceRuleRepository.findAllByOrderByPriorityNoAscRuleCodeAsc().stream()
                .filter(r -> cinemaId == null || cinemaId.equals(r.getCinemaId()))
                .filter(r -> status == null || status == r.getApprovalStatus())
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional
    public PriceRuleDto create(PriceRuleRequest request, AdminActionContext ctx) {
        String code = request.ruleCode().trim();
        if (priceRuleRepository.findByRuleCode(code).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ma quy tac gia da ton tai: " + code);
        }
        validateRequest(request);
        String screeningType = request.screeningTypeCode() == null || request.screeningTypeCode().isBlank()
                ? null
                : request.screeningTypeCode().trim();
        Set<Integer> weekdays = resolveWeekdays(request);
        PriceRuleEntity rule = new PriceRuleEntity(code, request.cinemaId(),
                request.roomTypeId(), request.seatTypeId(), request.filmId(), screeningType,
                legacyWeekday(weekdays),
                request.validFrom(), request.validTo(), request.basePrice(), request.priorityNo(),
                ApprovalStatus.DRAFT, ctx.actorUserId());
        rule.replaceWeekdayNos(collectionWeekdays(weekdays));
        PriceRuleEntity saved = priceRuleRepository.save(rule);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("ruleCode", code);
        after.put("basePrice", request.basePrice().toPlainString());
        after.put("seatTypeId", request.seatTypeId());
        if (request.filmId() != null) after.put("filmId", request.filmId());
        audit.record(ctx, "PRICE_RULE_CREATE", "PRICE_RULE", saved.getPriceRuleId(), null, after);
        return toDto(saved);
    }

    @Override
    @Transactional
    public PriceRuleDto update(Long priceRuleId, PriceRuleRequest request, AdminActionContext ctx) {
        PriceRuleEntity rule = priceRuleRepository.findById(priceRuleId)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay quy tac gia " + priceRuleId));
        if (rule.getApprovalStatus() == ApprovalStatus.RETIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Quy tac da ngung ap dung khong the chinh sua.");
        }
        if (!rule.getRuleCode().equals(request.ruleCode().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khong the thay doi ma quy tac gia.");
        }
        validateRequest(request);

        Map<String, Object> before = ruleSnapshot(rule);
        String screeningType = request.screeningTypeCode() == null || request.screeningTypeCode().isBlank()
                ? null
                : request.screeningTypeCode().trim();
        Set<Integer> weekdays = resolveWeekdays(request);
        rule.updateDetails(request.cinemaId(), request.roomTypeId(), request.seatTypeId(), request.filmId(),
                screeningType, legacyWeekday(weekdays), request.validFrom(), request.validTo(), request.basePrice(),
                request.priorityNo());
        rule.replaceWeekdayNos(collectionWeekdays(weekdays));
        priceRuleRepository.save(rule);
        Map<String, Object> after = ruleSnapshot(rule);
        audit.record(ctx, "PRICE_RULE_UPDATE", "PRICE_RULE", priceRuleId, before, after);
        return toDto(rule);
    }

    private void validateRequest(PriceRuleRequest request) {
        if (request.validTo() != null && !request.validTo().isAfter(request.validFrom())) {
            throw new IllegalArgumentException("validTo phai sau validFrom");
        }
        CinemaEntity cinema = request.cinemaId() == null ? null : cinemaRepository.findById(request.cinemaId())
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay rap " + request.cinemaId()));
        if (request.roomTypeId() != null) {
            RoomTypeEntity roomType = roomTypeRepository.findById(request.roomTypeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay loai phong " + request.roomTypeId()));
            if (cinema == null) {
                throw new IllegalArgumentException("Hãy chọn rạp trước khi chọn loại phòng vì danh mục thuộc từng chuỗi.");
            }
            if (!roomType.getChainId().equals(cinema.getChainId())) {
                throw new IllegalArgumentException("Loại phòng không thuộc chuỗi của rạp đã chọn.");
            }
        }
        if (!seatTypeRepository.existsById(request.seatTypeId())) {
            throw new ResourceNotFoundException("Khong tim thay loai ghe " + request.seatTypeId());
        }
        if (request.filmId() != null && !filmRepository.existsById(request.filmId())) {
            throw new ResourceNotFoundException("Khong tim thay phim " + request.filmId());
        }
    }

    private Set<Integer> resolveWeekdays(PriceRuleRequest request) {
        if (request.weekdayNos() == null) {
            return request.weekdayNo() == null ? allWeekdays() : Set.of(request.weekdayNo());
        }
        if (request.weekdayNos().stream().anyMatch(day -> day == null || day < 1 || day > 7)) {
            throw new IllegalArgumentException("Ngày áp dụng phải nằm trong khoảng Thứ Hai đến Chủ nhật.");
        }
        Set<Integer> weekdays = new TreeSet<>(request.weekdayNos());
        if (weekdays.size() != request.weekdayNos().size()) {
            throw new IllegalArgumentException("Danh sách thứ áp dụng không được trùng.");
        }
        if (request.weekdayNo() != null && !request.weekdayNos().isEmpty()) {
            throw new IllegalArgumentException("Chỉ gửi weekdayNo hoặc weekdayNos, không gửi đồng thời cả hai.");
        }
        return weekdays.isEmpty() ? allWeekdays() : weekdays;
    }

    private Set<Integer> allWeekdays() {
        return Set.of(1, 2, 3, 4, 5, 6, 7);
    }

    private Integer legacyWeekday(Set<Integer> weekdays) {
        return weekdays.size() == 1 ? weekdays.iterator().next() : null;
    }

    private Set<Integer> collectionWeekdays(Set<Integer> weekdays) {
        if (weekdays.size() == 1 || weekdays.size() == 7) return Set.of();
        return new LinkedHashSet<>(weekdays);
    }

    private Map<String, Object> ruleSnapshot(PriceRuleEntity rule) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("ruleCode", rule.getRuleCode());
        snapshot.put("cinemaId", rule.getCinemaId());
        snapshot.put("roomTypeId", rule.getRoomTypeId());
        snapshot.put("seatTypeId", rule.getSeatTypeId());
        snapshot.put("filmId", rule.getFilmId());
        snapshot.put("screeningTypeCode", rule.getScreeningTypeCode());
        snapshot.put("weekdayNo", rule.getWeekdayNo());
        snapshot.put("weekdayNos", rule.getWeekdayNos());
        snapshot.put("validFrom", rule.getValidFrom());
        snapshot.put("validTo", rule.getValidTo());
        snapshot.put("basePrice", rule.getBasePrice().toPlainString());
        snapshot.put("priorityNo", rule.getPriorityNo());
        snapshot.put("approvalStatus", rule.getApprovalStatus().name());
        return snapshot;
    }

    @Override
    @Transactional
    public PriceRuleDto changeStatus(Long priceRuleId, ApprovalStatus status, AdminActionContext ctx) {
        PriceRuleEntity rule = priceRuleRepository.findById(priceRuleId)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay quy tac gia " + priceRuleId));
        ApprovalStatus current = rule.getApprovalStatus();
        if (current == status) {
            return toDto(rule);
        }
        if (!TRANSITIONS.getOrDefault(current, Set.of()).contains(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Khong the chuyen quy tac gia tu " + current + " sang " + status);
        }
        rule.changeApprovalStatus(status);
        priceRuleRepository.save(rule);
        audit.record(ctx, "PRICE_RULE_STATUS", "PRICE_RULE", priceRuleId, Map.of("status", current.name()),
                Map.of("status", status.name()));
        return toDto(rule);
    }

    private PriceRuleDto toDto(PriceRuleEntity r) {
        return new PriceRuleDto(r.getPriceRuleId(), r.getRuleCode(), r.getCinemaId(), r.getRoomTypeId(),
                r.getSeatTypeId(), r.getFilmId(), r.getScreeningTypeCode(), r.getWeekdayNo(), r.getWeekdayNos(),
                r.getValidFrom(), r.getValidTo(),
                r.getBasePrice(), r.getPriorityNo(), r.getApprovalStatus());
    }
}
