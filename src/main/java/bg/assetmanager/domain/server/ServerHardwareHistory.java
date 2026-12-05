package bg.assetmanager.domain.server;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

import bg.assetmanager.domain.user.User;

@Entity
@Table(name = "server_hardware_history")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ServerHardwareHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "server_id", nullable = false)
    private PhysicalServer server;

    @Column(name = "change_type", nullable = false, length = 50)
    private String changeType;    // INITIAL, UPGRADE, REPAIR, COMPONENT_REPLACED

    @Column(nullable = false, length = 100)
    private String component;     // RAM, DISK, CPU, GPU, PSU

    @Column(name = "old_value", length = 500)
    private String oldValue;

    @Column(name = "new_value", length = 500)
    private String newValue;

    @Column(precision = 10, scale = 2)
    private BigDecimal cost;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "performed_by_id")
    private User performedBy;

    @Column(name = "performed_at", nullable = false)
    private Instant performedAt;

    @Column(columnDefinition = "TEXT")
    private String notes;
}
