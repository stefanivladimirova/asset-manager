package bg.assetmanager.repository.decommission;

import bg.assetmanager.domain.decommission.DecommissionRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DecommissionRecordRepository extends JpaRepository<DecommissionRecord, Long> {

    List<DecommissionRecord> findByServerIdOrderByCreatedAtDesc(UUID serverId);
}
