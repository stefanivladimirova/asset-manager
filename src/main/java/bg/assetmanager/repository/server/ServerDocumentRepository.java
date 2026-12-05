package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.ServerDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServerDocumentRepository extends JpaRepository<ServerDocument, Long> {
    List<ServerDocument> findByServerIdOrderByUploadedAtDesc(UUID serverId);
    Optional<ServerDocument> findByIdAndServerId(Long id, UUID serverId);
}
