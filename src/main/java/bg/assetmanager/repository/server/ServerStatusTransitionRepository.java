package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.ServerStatusTransition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ServerStatusTransitionRepository extends JpaRepository<ServerStatusTransition, Long> {

    List<ServerStatusTransition> findByServerIdOrderByCreatedAtDesc(UUID serverId);
}
