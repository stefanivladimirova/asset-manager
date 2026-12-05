package bg.assetmanager.domain.server;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "vm_metrics_snapshots")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VmMetricsSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vm_id", nullable = false)
    private VirtualMachine vm;

    @Column(name = "cpu_usage_pct", precision = 5, scale = 2)
    private BigDecimal cpuUsagePct;

    @Column(name = "ram_usage_pct", precision = 5, scale = 2)
    private BigDecimal ramUsagePct;

    @Column(name = "disk_usage_pct", precision = 5, scale = 2)
    private BigDecimal diskUsagePct;

    @Column(name = "network_rx_mb", precision = 10, scale = 2)
    private BigDecimal networkRxMb;

    @Column(name = "network_tx_mb", precision = 10, scale = 2)
    private BigDecimal networkTxMb;

    @CreationTimestamp
    @Column(name = "recorded_at", updatable = false)
    private Instant recordedAt;
}
