package vn.thefilm.backend.entity;

import java.time.OffsetDateTime;
import jakarta.persistence.*;
import vn.thefilm.backend.enums.LeaveRequestStatus;

@Entity
@Table(name = "leave_request")
public class LeaveRequestEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "leave_request_id")
    private Long leaveRequestId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private EmployeeEntity employee;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leave_type_id", nullable = false)
    private LeaveTypeEntity leaveType;
    @Column(name = "starts_at", nullable = false)
    private OffsetDateTime startsAt;
    @Column(name = "ends_at", nullable = false)
    private OffsetDateTime endsAt;
    @Column(name = "reason", length = 1000)
    private String reason;
    @Enumerated(EnumType.STRING)
    @Column(name = "request_status", nullable = false)
    private LeaveRequestStatus status;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by", nullable = false)
    private AppUserEntity requestedBy;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private AppUserEntity reviewedBy;
    @Column(name = "requested_at", nullable = false)
    private OffsetDateTime requestedAt;
    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    protected LeaveRequestEntity() { }
    public LeaveRequestEntity(EmployeeEntity employee, LeaveTypeEntity leaveType, OffsetDateTime startsAt,
            OffsetDateTime endsAt, String reason, AppUserEntity requestedBy) {
        this.employee = employee; this.leaveType = leaveType; this.startsAt = startsAt; this.endsAt = endsAt;
        this.reason = reason; this.requestedBy = requestedBy;
        this.status = LeaveRequestStatus.PENDING; this.requestedAt = OffsetDateTime.now();
    }
    public void review(LeaveRequestStatus status, AppUserEntity reviewer, OffsetDateTime reviewedAt) {
        this.status = status; this.reviewedBy = reviewer; this.reviewedAt = reviewedAt;
    }
    public Long getLeaveRequestId() { return leaveRequestId; }
    public EmployeeEntity getEmployee() { return employee; }
    public LeaveTypeEntity getLeaveType() { return leaveType; }
    public OffsetDateTime getStartsAt() { return startsAt; }
    public OffsetDateTime getEndsAt() { return endsAt; }
    public String getReason() { return reason; }
    public LeaveRequestStatus getStatus() { return status; }
    public OffsetDateTime getRequestedAt() { return requestedAt; }
    public OffsetDateTime getReviewedAt() { return reviewedAt; }
}
