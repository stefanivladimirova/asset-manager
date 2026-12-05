package bg.assetmanager.domain.server;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

import bg.assetmanager.domain.user.User;

@Entity
@Table(name = "server_status_transitions")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ServerStatusTransition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "server_id", nullable = false)
    private PhysicalServer server;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status")
    private ServerStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false)
    private ServerStatus toStatus;

    @Column(name = "trigger_event", nullable = false, length = 100)
    private String triggerEvent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "triggered_by_id")
    private User triggeredBy;

    @Column(name = "mfa_verified", nullable = false)
    @Builder.Default
    private boolean mfaVerified = false;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;
}
