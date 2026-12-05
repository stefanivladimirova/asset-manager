package bg.assetmanager.repository.allocation;

import bg.assetmanager.domain.allocation.ResourceQuota;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface ResourceQuotaRepository extends JpaRepository<ResourceQuota, Long> {

    Optional<ResourceQuota> findByUserId(UUID userId);

    Optional<ResourceQuota> findByProjectName(String projectName);

    @Query("""
        SELECT COALESCE(SUM(v.vcpuCount), 0)
        FROM VirtualMachine v
        WHERE v.assignedUser.id = :userId
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE)
        """)
    BigDecimal sumVcpuByUser(UUID userId);

    @Query("""
        SELECT COALESCE(SUM(v.ramGb), 0)
        FROM VirtualMachine v
        WHERE v.assignedUser.id = :userId
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE)
        """)
    BigDecimal sumRamByUser(UUID userId);

    @Query("""
        SELECT COALESCE(SUM(v.diskGb), 0)
        FROM VirtualMachine v
        WHERE v.assignedUser.id = :userId
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE)
        """)
    BigDecimal sumDiskByUser(UUID userId);

    @Query("""
        SELECT COALESCE(SUM(v.vcpuCount), 0)
        FROM VirtualMachine v
        WHERE v.assignedProject = :project
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE)
        """)
    BigDecimal sumVcpuByProject(String project);

    @Query("""
        SELECT COALESCE(SUM(v.ramGb), 0)
        FROM VirtualMachine v
        WHERE v.assignedProject = :project
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE)
        """)
    BigDecimal sumRamByProject(String project);

    @Query("""
        SELECT COALESCE(SUM(v.diskGb), 0)
        FROM VirtualMachine v
        WHERE v.assignedProject = :project
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE)
        """)
    BigDecimal sumDiskByProject(String project);
}
