package bg.assetmanager.repository.request;

import bg.assetmanager.domain.request.RequestStatus;
import bg.assetmanager.domain.request.ResourceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

public interface ResourceRequestRepository extends JpaRepository<ResourceRequest, UUID> {

    Page<ResourceRequest> findByRequesterId(UUID requesterId, Pageable pageable);

    Page<ResourceRequest> findByStatus(RequestStatus status, Pageable pageable);

    @Query("""
        SELECT r FROM ResourceRequest r
        WHERE (:status IS NULL OR r.status = :status)
        ORDER BY r.createdAt DESC
        """)
    Page<ResourceRequest> findAllFiltered(RequestStatus status, Pageable pageable);
}
