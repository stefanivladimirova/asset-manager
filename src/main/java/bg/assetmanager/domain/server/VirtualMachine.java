package bg.assetmanager.domain.server;

import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "virtual_machines")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VirtualMachine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "physical_server_id", nullable = false)
    private PhysicalServer physicalServer;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private VmType type = VmType.VM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private VmStatus status = VmStatus.CREATING;

    // Ресурси — AWS-подобни единици (позволяват дробни стойности)
    @Column(name = "vcpu_count", nullable = false, precision = 5, scale = 2)
    private java.math.BigDecimal vcpuCount;

    @Column(name = "ram_gb", nullable = false, precision = 8, scale = 2)
    private java.math.BigDecimal ramGb;

    @Column(name = "disk_gb", nullable = false, precision = 10, scale = 2)
    private java.math.BigDecimal diskGb;

    @Column(name = "vgpu_count", precision = 5, scale = 2)
    private java.math.BigDecimal vgpuCount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_user_id")
    private User assignedUser;

    @Column(name = "assigned_project")
    private String assignedProject;

    @Column(name = "period_start")
    private LocalDate periodStart;

    @Column(name = "period_end")
    private LocalDate periodEnd;

    @Column(name = "resource_request_id")
    private UUID resourceRequestId;

    @Column(name = "os_image")
    private String osImage;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
