package vn.thefilm.backend.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.thefilm.backend.entity.LeaveRequestEntity;

@Repository
public interface LeaveRequestRepository extends JpaRepository<LeaveRequestEntity, Long> {
    List<LeaveRequestEntity> findByEmployee_EmployeeIdOrderByRequestedAtDesc(Long employeeId);

    @Query("""
            SELECT l FROM LeaveRequestEntity l
            JOIN FETCH l.employee e
            JOIN FETCH l.leaveType t
            ORDER BY l.requestedAt DESC
            """)
    List<LeaveRequestEntity> findAllDetailed();

    @Query("""
            SELECT l FROM LeaveRequestEntity l
            JOIN FETCH l.employee e
            JOIN FETCH l.leaveType t
            WHERE l.leaveRequestId = :id
            """)
    Optional<LeaveRequestEntity> findDetailedById(@Param("id") Long id);
}
