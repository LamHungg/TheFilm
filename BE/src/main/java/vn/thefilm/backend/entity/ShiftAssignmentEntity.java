package vn.thefilm.backend.entity;

import java.time.OffsetDateTime;
import jakarta.persistence.*;
import vn.thefilm.backend.enums.ShiftAssignmentStatus;

@Entity
@Table(name = "shift_assignment")
public class ShiftAssignmentEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "shift_assignment_id")
    private Long shiftAssignmentId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private EmployeeEntity employee;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cinema_id", nullable = false)
    private CinemaEntity cinema;
    @Column(name = "shift_template_id")
    private Long shiftTemplateId;
    @Column(name = "starts_at", nullable = false)
    private OffsetDateTime startsAt;
    @Column(name = "ends_at", nullable = false)
    private OffsetDateTime endsAt;
    @Column(name = "duty_code", length = 40)
    private String dutyCode;
    @Enumerated(EnumType.STRING)
    @Column(name = "assignment_status", nullable = false)
    private ShiftAssignmentStatus status;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by")
    private AppUserEntity assignedBy;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected ShiftAssignmentEntity() { }
    public ShiftAssignmentEntity(EmployeeEntity employee, CinemaEntity cinema, OffsetDateTime startsAt,
            OffsetDateTime endsAt, String dutyCode, AppUserEntity assignedBy) {
        this.employee = employee; this.cinema = cinema; this.startsAt = startsAt; this.endsAt = endsAt;
        this.dutyCode = dutyCode; this.assignedBy = assignedBy;
        this.status = ShiftAssignmentStatus.PLANNED; this.createdAt = OffsetDateTime.now();
    }
    public void updateStatus(ShiftAssignmentStatus status) { this.status = status; }
    public Long getShiftAssignmentId() { return shiftAssignmentId; }
    public EmployeeEntity getEmployee() { return employee; }
    public CinemaEntity getCinema() { return cinema; }
    public OffsetDateTime getStartsAt() { return startsAt; }
    public OffsetDateTime getEndsAt() { return endsAt; }
    public String getDutyCode() { return dutyCode; }
    public ShiftAssignmentStatus getStatus() { return status; }
}
