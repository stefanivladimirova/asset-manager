package bg.assetmanager.repository.allocation;

import bg.assetmanager.domain.allocation.VmAccessGrant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VmAccessGrantRepository extends JpaRepository<VmAccessGrant, Long> {

    List<VmAccessGrant> findByVmId(UUID vmId);

    List<VmAccessGrant> findByUserId(UUID userId);

    Optional<VmAccessGrant> findByVmIdAndUserId(UUID vmId, UUID userId);

    boolean existsByVmIdAndUserId(UUID vmId, UUID userId);

    @Modifying
    @Query("DELETE FROM VmAccessGrant g WHERE g.vm.id = :vmId AND g.user.id = :userId")
    void deleteByVmIdAndUserId(UUID vmId, UUID userId);
}
