package bg.assetmanager.domain.maintenance;

import bg.assetmanager.domain.server.PhysicalServer;
import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "maintenance_windows")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MaintenanceWindow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "server_id", nullable = false)
    private PhysicalServer server;

    @Column(name = "maintenance_type", nullable = false, length = 50)
    private String maintenanceType;   // PLANNED, EMERGENCY, UPGRADE, INSPECTION

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "scheduled_start", nullable = false)
    private Instant scheduledStart;

    @Column(name = "scheduled_end")
    private Instant scheduledEnd;

    @Column(name = "actual_start")
    private Instant actualStart;

    @Column(name = "actual_end")
    private Instant actualEnd;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "SCHEDULED";   // SCHEDULED, IN_PROGRESS, COMPLETED, CANCELLED

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "technician_id")
    private User technician;

    @Column(name = "external_ticket_ref", length = 255)
    private String externalTicketRef;

    @Column(columnDefinition = "TEXT")
    private String findings;

    @Column(name = "actions_taken", columnDefinition = "TEXT")
    private String actionsTaken;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = Instant.now();
    }
}
