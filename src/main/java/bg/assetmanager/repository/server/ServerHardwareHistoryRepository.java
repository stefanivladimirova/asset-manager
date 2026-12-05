package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.ServerHardwareHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ServerHardwareHistoryRepository extends JpaRepository<ServerHardwareHistory, Long> {

    List<ServerHardwareHistory> findByServerIdOrderByPerformedAtAsc(UUID serverId);
}
