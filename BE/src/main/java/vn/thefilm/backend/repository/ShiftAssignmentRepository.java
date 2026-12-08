package vn.thefilm.backend.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.thefilm.backend.entity.ShiftAssignmentEntity;

@Repository
public interface ShiftAssignmentRepository extends JpaRepository<ShiftAssignmentEntity, Long> {
    @Query("""
            SELECT s FROM ShiftAssignmentEntity s
            JOIN FETCH s.employee e
            JOIN FETCH s.cinema c
            WHERE c.cinemaId = :cinemaId AND s.startsAt < :endsAt AND s.endsAt > :startsAt
            ORDER BY s.startsAt, e.fullName
            """)
    List<ShiftAssignmentEntity> findOverlappingCinemaShifts(@Param("cinemaId") Long cinemaId,
            @Param("startsAt") OffsetDateTime startsAt, @Param("endsAt") OffsetDateTime endsAt);

    @Query("""
            SELECT COUNT(s) FROM ShiftAssignmentEntity s
            WHERE s.employee.employeeId = :employeeId AND s.status <> vn.thefilm.backend.enums.ShiftAssignmentStatus.CANCELLED
              AND s.startsAt < :endsAt AND s.endsAt > :startsAt
            """)
    long countEmployeeOverlaps(@Param("employeeId") Long employeeId,
            @Param("startsAt") OffsetDateTime startsAt, @Param("endsAt") OffsetDateTime endsAt);

    @Query("""
            SELECT s FROM ShiftAssignmentEntity s
            JOIN FETCH s.employee e
            JOIN FETCH s.cinema c
            WHERE s.shiftAssignmentId = :id
            """)
    Optional<ShiftAssignmentEntity> findDetailedById(@Param("id") Long id);

    @Query("""
            SELECT s FROM ShiftAssignmentEntity s
            JOIN FETCH s.employee e
            JOIN FETCH s.cinema c
            WHERE s.shiftAssignmentId = :id AND c.cinemaId = :cinemaId
            """)
    Optional<ShiftAssignmentEntity> findDetailedByIdAndCinema(@Param("id") Long id, @Param("cinemaId") Long cinemaId);
}
