package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.VirtualMachine;
import bg.assetmanager.domain.server.VmStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface VirtualMachineRepository extends JpaRepository<VirtualMachine, UUID> {

    List<VirtualMachine> findByPhysicalServerId(UUID serverId);

    Page<VirtualMachine> findByPhysicalServerId(UUID serverId, Pageable pageable);

    List<VirtualMachine> findByPhysicalServerIdAndStatus(UUID serverId, VmStatus status);

    Page<VirtualMachine> findByPhysicalServerIdAndStatus(UUID serverId, VmStatus status, Pageable pageable);

    Page<VirtualMachine> findByStatus(VmStatus status, Pageable pageable);

    List<VirtualMachine> findByAssignedUserId(UUID userId);

    boolean existsByPhysicalServerIdAndStatusIn(UUID serverId, List<VmStatus> statuses);

    List<VirtualMachine> findByStatus(VmStatus status);

    @Modifying
    @Query("UPDATE VirtualMachine v SET v.status = :newStatus WHERE v.physicalServer.id = :serverId AND v.status = :currentStatus")
    int bulkUpdateStatus(UUID serverId, VmStatus currentStatus, VmStatus newStatus);

    @Query("""
        SELECT COALESCE(SUM(v.vcpuCount), 0)
        FROM VirtualMachine v
        WHERE v.physicalServer.id = :serverId
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE,
                           bg.assetmanager.domain.server.VmStatus.SUSPENDED)
        """)
    BigDecimal sumVcpuByServer(UUID serverId);

    @Query("""
        SELECT COALESCE(SUM(v.ramGb), 0)
        FROM VirtualMachine v
        WHERE v.physicalServer.id = :serverId
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE,
                           bg.assetmanager.domain.server.VmStatus.SUSPENDED)
        """)
    BigDecimal sumRamByServer(UUID serverId);

    @Query("""
        SELECT COALESCE(SUM(v.diskGb), 0)
        FROM VirtualMachine v
        WHERE v.physicalServer.id = :serverId
          AND v.status IN (bg.assetmanager.domain.server.VmStatus.CREATING,
                           bg.assetmanager.domain.server.VmStatus.ACTIVE,
                           bg.assetmanager.domain.server.VmStatus.SUSPENDED)
        """)
    BigDecimal sumDiskByServer(UUID serverId);
}

