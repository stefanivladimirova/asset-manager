package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.VmMetricsSnapshot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VmMetricsSnapshotRepository extends JpaRepository<VmMetricsSnapshot, Long> {

    List<VmMetricsSnapshot> findByVmIdOrderByRecordedAtDesc(UUID vmId, Pageable pageable);

    // Latest snapshot per VM — used by dashboard
    @Query("SELECT s FROM VmMetricsSnapshot s WHERE s.vm.id = :vmId ORDER BY s.recordedAt DESC LIMIT 1")
    Optional<VmMetricsSnapshot> findLatestByVmId(UUID vmId);
}
