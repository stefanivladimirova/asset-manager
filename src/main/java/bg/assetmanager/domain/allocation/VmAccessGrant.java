package bg.assetmanager.domain.allocation;

import bg.assetmanager.domain.server.VirtualMachine;
import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "vm_access_grants")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VmAccessGrant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vm_id", nullable = false)
    private VirtualMachine vm;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "access_role", nullable = false, length = 20)
    @Builder.Default
    private String accessRole = "VIEWER";  // OWNER, OPERATOR, VIEWER

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by")
    private User grantedBy;

    @CreationTimestamp
    @Column(name = "granted_at", updatable = false)
    private Instant grantedAt;
}
