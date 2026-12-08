package vn.thefilm.backend.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vn.thefilm.backend.entity.LeaveTypeEntity;

@Repository
public interface LeaveTypeRepository extends JpaRepository<LeaveTypeEntity, Long> {
    List<LeaveTypeEntity> findByStatusOrderByLeaveNameAsc(String status);
    Optional<LeaveTypeEntity> findByLeaveTypeIdAndStatus(Long leaveTypeId, String status);
}
