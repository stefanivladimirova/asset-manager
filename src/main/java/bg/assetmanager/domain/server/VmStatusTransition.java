package bg.assetmanager.domain.server;

import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "vm_status_transitions")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VmStatusTransition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vm_id", nullable = false)
    private VirtualMachine vm;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status")
    private VmStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false)
    private VmStatus toStatus;

    @Column(name = "trigger_reason", nullable = false, length = 100)
    private String triggerReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "triggered_by_id")
    private User triggeredBy;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;
}
