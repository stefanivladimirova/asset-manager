package bg.assetmanager.domain.allocation;

import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "resource_quotas")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResourceQuota {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "project_name")
    private String projectName;

    @Column(name = "max_vcpu", precision = 8, scale = 2)
    private BigDecimal maxVcpu;

    @Column(name = "max_ram_gb", precision = 10, scale = 2)
    private BigDecimal maxRamGb;

    @Column(name = "max_disk_gb", precision = 12, scale = 2)
    private BigDecimal maxDiskGb;

    @Column(name = "max_vgpu", precision = 6, scale = 2)
    private BigDecimal maxVgpu;

    @Column(columnDefinition = "TEXT")
    private String notes;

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
