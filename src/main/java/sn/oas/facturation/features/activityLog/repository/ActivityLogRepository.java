package sn.oas.facturation.features.activityLog.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import sn.oas.facturation.features.activityLog.data.entity.ActivityLog;

import java.util.List;

@Repository
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long>, JpaSpecificationExecutor<ActivityLog> {

    @Query("SELECT DISTINCT a.module FROM ActivityLog a WHERE a.module IS NOT NULL ORDER BY a.module")
    List<String> findDistinctModules();
}
