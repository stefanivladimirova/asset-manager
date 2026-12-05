package bg.assetmanager.repository.audit;

import bg.assetmanager.domain.audit.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Page<AuditLog> findByEntityTypeAndEntityId(String entityType, String entityId, Pageable pageable);

    Page<AuditLog> findByPerformedBy(UUID userId, Pageable pageable);

    Page<AuditLog> findByCreatedAtBetween(Instant from, Instant to, Pageable pageable);

    Page<AuditLog> findByAction(String action, Pageable pageable);

    long countByAction(String action);

    long countByActionAndCreatedAtAfter(String action, Instant after);

    List<AuditLog> findTop20ByActionOrderByCreatedAtDesc(String action);

    @Query("SELECT a.ipAddress, COUNT(a) as cnt FROM AuditLog a " +
           "WHERE a.action = :action AND a.createdAt > :after " +
           "GROUP BY a.ipAddress ORDER BY cnt DESC")
    List<Object[]> countByIpSince(String action, Instant after);

    @Query("SELECT a FROM AuditLog a WHERE a.createdAt >= :from " +
           "AND (:entityType IS NULL OR a.entityType = :entityType) " +
           "AND (:action IS NULL OR a.action = :action) " +
           "ORDER BY a.createdAt DESC")
    Page<AuditLog> findFiltered(Instant from, String entityType, String action, Pageable pageable);
}
