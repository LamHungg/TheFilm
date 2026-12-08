package vn.thefilm.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import vn.thefilm.backend.entity.AdminChangeRequestEntity;

@Repository
public interface AdminChangeRequestRepository extends JpaRepository<AdminChangeRequestEntity, Long> {
    List<AdminChangeRequestEntity> findTop100ByOrderByCreatedAtDesc();
    List<AdminChangeRequestEntity> findTop100ByStatusOrderByCreatedAtDesc(String status);
    List<AdminChangeRequestEntity> findTop20ByRequestedByUserIdOrderByCreatedAtDesc(Long requestedByUserId);
}
