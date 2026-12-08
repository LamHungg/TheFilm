package vn.thefilm.backend.entity;

import java.time.OffsetDateTime;
import jakarta.persistence.*;
import vn.thefilm.backend.enums.AttendanceStatus;

@Entity
@Table(name = "attendance_record")
public class AttendanceRecordEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "attendance_record_id")
    private Long attendanceRecordId;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shift_assignment_id", nullable = false, unique = true)
    private ShiftAssignmentEntity shiftAssignment;
    @Column(name = "clock_in_at")
    private OffsetDateTime clockInAt;
    @Column(name = "clock_out_at")
    private OffsetDateTime clockOutAt;
    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_status", nullable = false)
    private AttendanceStatus status;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private AppUserEntity approvedBy;
    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;
    @Column(name = "note", length = 1000)
    private String note;

    protected AttendanceRecordEntity() { }
    public AttendanceRecordEntity(ShiftAssignmentEntity shiftAssignment) {
        this.shiftAssignment = shiftAssignment; this.status = AttendanceStatus.OPEN;
    }
    public void clockIn(OffsetDateTime time, String note) { this.clockInAt = time; this.note = note; }
    public void clockOut(OffsetDateTime time, String note) {
        this.clockOutAt = time; this.note = note; this.status = AttendanceStatus.SUBMITTED;
    }
    public void review(AttendanceStatus status, AppUserEntity reviewer, OffsetDateTime reviewedAt, String reason) {
        this.status = status; this.approvedBy = reviewer; this.approvedAt = reviewedAt; this.note = reason;
    }
    public Long getAttendanceRecordId() { return attendanceRecordId; }
    public ShiftAssignmentEntity getShiftAssignment() { return shiftAssignment; }
    public OffsetDateTime getClockInAt() { return clockInAt; }
    public OffsetDateTime getClockOutAt() { return clockOutAt; }
    public AttendanceStatus getStatus() { return status; }
    public OffsetDateTime getApprovedAt() { return approvedAt; }
    public String getNote() { return note; }
}
