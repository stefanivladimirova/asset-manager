package bg.assetmanager.domain.decommission;

import bg.assetmanager.domain.server.PhysicalServer;
import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "decommission_records")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class DecommissionRecord {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "server_id", nullable = false)
    private PhysicalServer server;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "vm_disposition", nullable = false, length = 20)
    private String vmDisposition;   // DELETED | MIGRATED

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_server_id")
    private PhysicalServer targetServer;

    @Column(name = "vms_affected", nullable = false)
    private int vmsAffected;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decommissioned_by_id")
    private User decommissionedBy;

    @Column(name = "mfa_verified", nullable = false)
    private boolean mfaVerified;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
