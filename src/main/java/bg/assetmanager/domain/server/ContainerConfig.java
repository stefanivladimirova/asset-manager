package bg.assetmanager.domain.server;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "container_configs")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ContainerConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vm_id", nullable = false)
    private VirtualMachine vm;

    @Column(name = "image_name", nullable = false, length = 500)
    private String imageName;

    @Column(name = "image_tag", nullable = false, length = 100)
    @Builder.Default
    private String imageTag = "latest";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "port_mappings", columnDefinition = "jsonb")
    @Builder.Default
    private String portMappings = "[]";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "env_vars", columnDefinition = "jsonb")
    @Builder.Default
    private String envVars = "{}";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "volumes", columnDefinition = "jsonb")
    @Builder.Default
    private String volumes = "[]";

    @Column(name = "restart_policy", nullable = false, length = 50)
    @Builder.Default
    private String restartPolicy = "unless-stopped";

    @Column(name = "network_mode", length = 100)
    private String networkMode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "resource_limits", columnDefinition = "jsonb")
    private String resourceLimits;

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
