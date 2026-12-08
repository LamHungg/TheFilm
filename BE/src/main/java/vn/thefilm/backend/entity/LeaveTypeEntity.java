package vn.thefilm.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "leave_type")
public class LeaveTypeEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "leave_type_id")
    private Long leaveTypeId;
    @Column(name = "leave_code", nullable = false, length = 30)
    private String leaveCode;
    @Column(name = "leave_name", nullable = false, length = 100)
    private String leaveName;
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "paid_flag", nullable = false, length = 1)
    private String paidFlag;
    @Column(name = "status", nullable = false, length = 20)
    private String status;
    protected LeaveTypeEntity() { }
    public Long getLeaveTypeId() { return leaveTypeId; }
    public String getLeaveCode() { return leaveCode; }
    public String getLeaveName() { return leaveName; }
    public boolean isPaid() { return "Y".equals(paidFlag); }
}
