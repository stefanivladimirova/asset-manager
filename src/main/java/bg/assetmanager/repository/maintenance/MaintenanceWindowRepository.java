package bg.assetmanager.repository.maintenance;

import bg.assetmanager.domain.maintenance.MaintenanceWindow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MaintenanceWindowRepository extends JpaRepository<MaintenanceWindow, Long> {

    List<MaintenanceWindow> findByServerIdOrderByScheduledStartDesc(UUID serverId);

    List<MaintenanceWindow> findByStatus(String status);

    Optional<MaintenanceWindow> findByServerIdAndStatus(UUID serverId, String status);

    @Query("""
        SELECT mw FROM MaintenanceWindow mw
        WHERE mw.scheduledStart BETWEEN :from AND :to
        ORDER BY mw.scheduledStart ASC
        """)
    List<MaintenanceWindow> findScheduledBetween(Instant from, Instant to);
}
