package vn.thefilm.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class PasswordResetDtos {
    private PasswordResetDtos() { }

    public record RequestCode(
            @NotBlank(message = "Vui lòng nhập địa chỉ email.")
            @Email(message = "Địa chỉ email không hợp lệ.")
            String email) { }

    public record VerifyCode(
            @NotBlank(message = "Vui lòng nhập địa chỉ email.")
            @Email(message = "Địa chỉ email không hợp lệ.")
            String email,
            @NotBlank(message = "Vui lòng nhập mã xác minh.")
            @Pattern(regexp = "\\d{6}", message = "Mã xác minh gồm đúng 6 chữ số.")
            String code) { }

    public record ConfirmReset(
            @NotBlank(message = "Vui lòng nhập địa chỉ email.")
            @Email(message = "Địa chỉ email không hợp lệ.")
            String email,
            @NotBlank(message = "Vui lòng nhập mã xác minh.")
            @Pattern(regexp = "\\d{6}", message = "Mã xác minh gồm đúng 6 chữ số.")
            String code,
            @NotBlank(message = "Vui lòng nhập mật khẩu mới.")
            @Size(min = 6, max = 128, message = "Mật khẩu mới phải có từ 6 đến 128 ký tự.")
            String newPassword) { }
}
