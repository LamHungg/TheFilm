package vn.thefilm.backend.dto;

import java.time.LocalDate;
import java.util.List;
import jakarta.validation.constraints.*;
import vn.thefilm.backend.enums.*;

public final class WorkforceDtos {
    private WorkforceDtos() { }
    public record EmployeeRequest(@NotNull @Positive Long chainId,
            @NotBlank @Size(max=40) String employeeCode, @NotBlank @Size(max=200) String fullName,
            @Past LocalDate dateOfBirth, @Size(max=30) String phone,
            @Email @Size(max=320) String email, LocalDate hiredOn,
            String accountMode, @Email @Size(max=320) String accountEmail,
            @Size(min=6, max=72) String initialPassword, String roleCode,
            @NotNull @Positive Long cinemaId, @NotNull @Positive Long departmentId,
            @NotNull @Positive Long jobPositionId) {
        public EmployeeRequest(Long chainId, String employeeCode, String fullName, LocalDate dateOfBirth,
                String phone, String email, LocalDate hiredOn) {
            this(chainId, employeeCode, fullName, dateOfBirth, phone, email, hiredOn,
                    null, null, null, null, null, null, null);
        }
    }
    public record StatusRequest(@NotNull EmployeeStatus status,
            @NotBlank @Size(max=500) String reason) { }
    public record AssignmentRequest(@NotNull @Positive Long cinemaId, @Positive Long departmentId,
            @NotNull @Positive Long jobPositionId, @NotNull LocalDate validFrom, LocalDate validTo) { }
    public record EndAssignmentRequest(@NotNull LocalDate validTo) { }
    public record AssignmentDto(Long assignmentId, Long employeeId, Long cinemaId, Long departmentId,
            Long jobPositionId, LocalDate validFrom, LocalDate validTo, EmployeeAssignmentStatus status) { }
    public record EmployeeDetail(EmployeeDto employee, List<AssignmentDto> assignments) { }
    public record CatalogRequest(@NotNull @Positive Long chainId, @NotBlank @Size(max=40) String code,
            @NotBlank @Size(max=150) String name, @NotNull ActiveStatus status) { }
    public record CatalogDto(Long id, Long chainId, String code, String name, ActiveStatus status) { }
    public record ProvisionAccountRequest(
            @NotBlank @Email @Size(max = 320) String accountEmail,
            @NotBlank @Size(min = 6, max = 72) String initialPassword,
            @NotBlank String roleCode) { }
}
