package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.ContainerConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ContainerConfigRepository extends JpaRepository<ContainerConfig, Long> {

    Optional<ContainerConfig> findByVmId(UUID vmId);

    boolean existsByVmId(UUID vmId);
}
