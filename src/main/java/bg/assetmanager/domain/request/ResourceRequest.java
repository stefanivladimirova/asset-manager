package bg.assetmanager.domain.request;

import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "resource_requests")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResourceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    private User requester;

    @Column
    private String department;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String purpose;

    // Технически изисквания
    @Column(name = "required_cpu")
    private Integer requiredCpu;

    @Column(name = "required_ram_gb")
    private Integer requiredRamGb;

    @Column(name = "required_disk_gb")
    private Integer requiredDiskGb;

    @Column(name = "expected_users")
    private Integer expectedUsers;

    @Enumerated(EnumType.STRING)
    private RequestPriority priority;

    @Column(columnDefinition = "TEXT")
    private String justification;

    // Период на използване
    @Column(name = "period_start")
    private LocalDate periodStart;

    @Column(name = "period_end")
    private LocalDate periodEnd;

    // Статус
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private RequestStatus status = RequestStatus.SUBMITTED;

    // SHA-256 на съдържанието — МП изискване за machine-readable export
    @Column(name = "content_hash", length = 64)
    private String contentHash;

    // История на одобренията — JSONB масив
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "approval_history", columnDefinition = "jsonb")
    @Builder.Default
    private String approvalHistory = "[]";

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
