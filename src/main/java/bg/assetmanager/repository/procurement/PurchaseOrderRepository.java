package bg.assetmanager.repository.procurement;

import bg.assetmanager.domain.procurement.PurchaseOrder;
import bg.assetmanager.domain.procurement.PurchaseOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {

    Page<PurchaseOrder> findByStatus(PurchaseOrderStatus status, Pageable pageable);

    Optional<PurchaseOrder> findByResourceRequestId(UUID requestId);
}
