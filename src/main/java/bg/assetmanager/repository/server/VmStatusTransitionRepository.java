package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.VmStatusTransition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VmStatusTransitionRepository extends JpaRepository<VmStatusTransition, Long> {

    List<VmStatusTransition> findByVmIdOrderByCreatedAtAsc(UUID vmId);
}
