package vn.thefilm.backend.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "admin_change_request")
public class AdminChangeRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "change_request_id")
    private Long changeRequestId;

    @Column(name = "module_code", nullable = false, length = 40)
    private String moduleCode;

    @Column(name = "action_code", nullable = false, length = 80)
    private String actionCode;

    @Column(name = "target_id")
    private Long targetId;

    @Column(name = "secondary_id")
    private Long secondaryId;

    @Column(name = "cinema_id")
    private Long cinemaId;

    @Column(name = "summary", nullable = false, length = 500)
    private String summary;

    @Column(name = "payload_json", nullable = false, columnDefinition = "CLOB")
    private String payloadJson;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "requested_by_user_id")
    private Long requestedByUserId;

    @Column(name = "requested_by_name", length = 200)
    private String requestedByName;

    @Column(name = "requested_by_email", length = 320)
    private String requestedByEmail;

    @Column(name = "reviewed_by_user_id")
    private Long reviewedByUserId;

    @Column(name = "reviewed_by_name", length = 200)
    private String reviewedByName;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Column(name = "applied_result", length = 500)
    private String appliedResult;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    protected AdminChangeRequestEntity() { }

    public AdminChangeRequestEntity(String moduleCode, String actionCode, Long targetId, Long secondaryId,
            Long cinemaId, String summary, String payloadJson,
            Long requestedByUserId, String requestedByName, String requestedByEmail) {
        this.moduleCode = moduleCode;
        this.actionCode = actionCode;
        this.targetId = targetId;
        this.secondaryId = secondaryId;
        this.cinemaId = cinemaId;
        this.summary = summary;
        this.payloadJson = payloadJson;
        this.status = "PENDING";
        this.requestedByUserId = requestedByUserId;
        this.requestedByName = requestedByName;
        this.requestedByEmail = requestedByEmail;
        this.createdAt = OffsetDateTime.now();
    }

    public void approve(Long reviewerUserId, String reviewerName, String note, String appliedResult) {
        this.status = "APPROVED";
        this.reviewedByUserId = reviewerUserId;
        this.reviewedByName = reviewerName;
        this.reviewNote = note;
        this.appliedResult = appliedResult;
        this.reviewedAt = OffsetDateTime.now();
    }

    public void reject(Long reviewerUserId, String reviewerName, String note) {
        this.status = "REJECTED";
        this.reviewedByUserId = reviewerUserId;
        this.reviewedByName = reviewerName;
        this.reviewNote = note;
        this.reviewedAt = OffsetDateTime.now();
    }

    public Long getChangeRequestId() { return changeRequestId; }
    public String getModuleCode() { return moduleCode; }
    public String getActionCode() { return actionCode; }
    public Long getTargetId() { return targetId; }
    public Long getSecondaryId() { return secondaryId; }
    public Long getCinemaId() { return cinemaId; }
    public String getSummary() { return summary; }
    public String getPayloadJson() { return payloadJson; }
    public String getStatus() { return status; }
    public Long getRequestedByUserId() { return requestedByUserId; }
    public String getRequestedByName() { return requestedByName; }
    public String getRequestedByEmail() { return requestedByEmail; }
    public Long getReviewedByUserId() { return reviewedByUserId; }
    public String getReviewedByName() { return reviewedByName; }
    public String getReviewNote() { return reviewNote; }
    public String getAppliedResult() { return appliedResult; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getReviewedAt() { return reviewedAt; }
}
