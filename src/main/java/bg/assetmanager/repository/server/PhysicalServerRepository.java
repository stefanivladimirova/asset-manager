package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.PhysicalServer;
import bg.assetmanager.domain.server.ServerStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PhysicalServerRepository extends JpaRepository<PhysicalServer, UUID> {

    Optional<PhysicalServer> findByHostname(String hostname);

    boolean existsByHostname(String hostname);

    boolean existsByInventoryNumber(String inventoryNumber);

    Page<PhysicalServer> findByStatus(ServerStatus status, Pageable pageable);

    List<PhysicalServer> findByStatus(ServerStatus status);

    @Query("SELECT s FROM PhysicalServer s WHERE s.status NOT IN ('DECOMMISSIONED', 'REQUESTED')")
    List<PhysicalServer> findAllActive();

    @Query("""
        SELECT s FROM PhysicalServer s
        WHERE s.warrantyExpiryDate IS NOT NULL
          AND s.warrantyExpiryDate <= :expiryBefore
          AND s.status NOT IN (bg.assetmanager.domain.server.ServerStatus.DECOMMISSIONED)
        ORDER BY s.warrantyExpiryDate ASC
        """)
    List<PhysicalServer> findServersWithWarrantyExpiringSoon(LocalDate expiryBefore);
}
