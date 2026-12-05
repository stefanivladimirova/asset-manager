package bg.assetmanager.repository.server;

import bg.assetmanager.domain.server.RepairCost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface RepairCostRepository extends JpaRepository<RepairCost, Long> {

    List<RepairCost> findByServerIdOrderByRepairDateDesc(UUID serverId);

    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM RepairCost r WHERE r.server.id = :serverId")
    BigDecimal sumByServerId(@Param("serverId") UUID serverId);
}
