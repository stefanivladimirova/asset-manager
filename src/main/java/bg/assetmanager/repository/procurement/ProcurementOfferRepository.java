package bg.assetmanager.repository.procurement;

import bg.assetmanager.domain.procurement.ProcurementOffer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface ProcurementOfferRepository extends JpaRepository<ProcurementOffer, Long> {

    List<ProcurementOffer> findByResourceRequestId(UUID requestId);

    List<ProcurementOffer> findBySupplierId(Long supplierId);

    @Modifying
    @Query("UPDATE ProcurementOffer o SET o.preferred = false WHERE o.resourceRequest.id = :requestId")
    void clearPreferredForRequest(UUID requestId);
}
