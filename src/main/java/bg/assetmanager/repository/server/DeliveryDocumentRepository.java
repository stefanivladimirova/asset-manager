package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.DeliveryDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DeliveryDocumentRepository extends JpaRepository<DeliveryDocument, Long> {

    List<DeliveryDocument> findByServerId(UUID serverId);

    List<DeliveryDocument> findByServerIdAndDocType(UUID serverId, String docType);
}
