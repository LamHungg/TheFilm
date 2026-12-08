package vn.thefilm.backend.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.Size;

public final class AdminGovernanceDtos {
    private AdminGovernanceDtos() { }

    public record PendingApprovalResponse(boolean pendingApproval, Long changeRequestId, String message) { }

    public record ReviewDecisionRequest(@Size(max = 500) String note) { }

    public record ChangeRequestDto(
            Long changeRequestId,
            String moduleCode,
            String actionCode,
            Long targetId,
            Long secondaryId,
            Long cinemaId,
            String summary,
            String payloadJson,
            String status,
            Long requestedByUserId,
            String requestedByName,
            String requestedByEmail,
            String reviewedByName,
            String reviewNote,
            String appliedResult,
            OffsetDateTime createdAt,
            OffsetDateTime reviewedAt) { }

    public record AuditLogDto(
            Long auditEventId,
            Long actorUserId,
            String actorName,
            String actorEmail,
            Long cinemaId,
            String cinemaName,
            String actionCode,
            String objectType,
            String objectId,
            String beforeData,
            String afterData,
            String sourceIp,
            OffsetDateTime occurredAt) { }
}
