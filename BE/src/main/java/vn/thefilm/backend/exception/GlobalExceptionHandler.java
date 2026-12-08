package vn.thefilm.backend.exception;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mail.MailException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import vn.thefilm.backend.dto.ApiResponse;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(SeatUnavailableException.class)
    ResponseEntity<ApiResponse<Void>> handleSeatUnavailable(SeatUnavailableException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.failure("SEAT_UNAVAILABLE", exception.getMessage()));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.failure("RESOURCE_NOT_FOUND", exception.getMessage()));
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    ResponseEntity<ApiResponse<Void>> handleBadRequest(Exception exception) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.failure("INVALID_REQUEST", exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> fieldLabel(error.getField()) + ": " + validationMessage(error.getDefaultMessage()))
                .collect(Collectors.joining("; "));
        return ResponseEntity.badRequest()
                .body(ApiResponse.failure("VALIDATION_FAILED", message));
    }

    private static String fieldLabel(String field) {
        return switch (field) {
            case "campaignName" -> "Tên chiến dịch";
            case "discountType" -> "Loại giảm giá";
            case "discountValue" -> "Mức giảm";
            case "minimumOrderAmount" -> "Áp dụng cho đơn từ";
            case "maxDiscount" -> "Giảm tối đa mỗi đơn";
            case "budgetAmount" -> "Ngân sách chiến dịch";
            case "usageLimit" -> "Tổng lượt dùng";
            case "perCustomerLimit" -> "Lượt dùng mỗi khách";
            case "validFrom" -> "Thời điểm bắt đầu";
            case "validTo" -> "Thời điểm kết thúc";
            case "stackable" -> "Cộng dồn ưu đãi";
            case "voucherPrefix" -> "Tiền tố voucher";
            case "voucherCount" -> "Số mã voucher";
            case "status" -> "Trạng thái";
            default -> field.replaceAll("([a-z])([A-Z])", "$1 $2");
        };
    }

    private static String validationMessage(String message) {
        if (message == null) return "không hợp lệ.";
        if (message.equals("must not be null") || message.equals("must not be blank")
                || message.equals("must not be empty")) return "không được để trống.";
        if (message.startsWith("must be greater than or equal to ")) {
            return "phải lớn hơn hoặc bằng " + message.substring("must be greater than or equal to ".length()) + ".";
        }
        if (message.startsWith("must be less than or equal to ")) {
            return "phải nhỏ hơn hoặc bằng " + message.substring("must be less than or equal to ".length()) + ".";
        }
        if (message.startsWith("must match ")) return "không đúng định dạng.";
        return message;
    }

    @ExceptionHandler({jakarta.validation.ConstraintViolationException.class,
            org.springframework.web.method.annotation.HandlerMethodValidationException.class})
    ResponseEntity<ApiResponse<Void>> handleMethodValidation(Exception exception) {
        return ResponseEntity.badRequest().body(ApiResponse.failure("VALIDATION_FAILED", "Tham số không hợp lệ."));
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiResponse<Void>> handleDatabaseUnavailable(DataAccessException exception) {
        log.error("Database operation failed", exception);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.failure("DATABASE_UNAVAILABLE", "Không thể truy cập cơ sở dữ liệu."));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.failure("ACCESS_DENIED", exception.getMessage()));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.failure("UNAUTHORIZED", exception.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiResponse<Void>> handleResponseStatus(ResponseStatusException exception) {
        var status = exception.getStatusCode();
        String message = exception.getReason() == null || exception.getReason().isBlank()
                ? status.toString()
                : exception.getReason();
        return ResponseEntity.status(status)
                .body(ApiResponse.failure(status.toString(), message));
    }

    @ExceptionHandler(MailException.class)
    ResponseEntity<ApiResponse<Void>> handleMailDeliveryFailure(MailException exception) {
        log.error("Email delivery failed", exception);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.failure("EMAIL_DELIVERY_UNAVAILABLE",
                        "Chưa gửi được email xác minh. Máy chủ email chưa được cấu hình hoặc đang lỗi; vui lòng thử lại sau."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception exception) {
        log.error("Unexpected API error", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.failure("INTERNAL_ERROR", "Hệ thống gặp lỗi. Vui lòng thử lại sau."));
    }
}
