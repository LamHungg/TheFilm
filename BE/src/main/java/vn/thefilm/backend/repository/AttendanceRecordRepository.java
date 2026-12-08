package vn.thefilm.backend.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.thefilm.backend.entity.AttendanceRecordEntity;

@Repository
public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecordEntity, Long> {
    Optional<AttendanceRecordEntity> findByShiftAssignment_ShiftAssignmentId(Long shiftAssignmentId);

    @Query("""
            SELECT a FROM AttendanceRecordEntity a
            JOIN FETCH a.shiftAssignment s
            JOIN FETCH s.employee e
            JOIN FETCH s.cinema c
            WHERE c.cinemaId = :cinemaId
            ORDER BY s.startsAt DESC, e.fullName
            """)
    List<AttendanceRecordEntity> findByCinema(@Param("cinemaId") Long cinemaId);
}
