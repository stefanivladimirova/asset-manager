package bg.assetmanager.service.repair;

import bg.assetmanager.domain.server.PhysicalServer;
import bg.assetmanager.domain.server.RepairCost;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.RepairCostRepository;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.repair.RecordRepairCostRequest;
import bg.assetmanager.web.dto.repair.RepairCostDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RepairCostService {

    private final RepairCostRepository repairCostRepo;
    private final PhysicalServerRepository serverRepo;
    private final AuditService auditService;

    @Transactional
    public RepairCostDto record(UUID serverId, RecordRepairCostRequest req, User actor) {
        PhysicalServer server = serverRepo.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + serverId));

        RepairCost cost = RepairCost.builder()
            .server(server)
            .repairDate(req.repairDate())
            .amount(req.amount())
            .description(req.description())
            .underWarranty(req.underWarranty())
            .recordedBy(actor)
            .build();

        cost = repairCostRepo.save(cost);

        auditService.logEvent("SERVER", serverId.toString(), "REPAIR_COST_RECORDED", actor, null, false,
            String.format("Repair cost %.2f recorded: %s", req.amount(), req.description()));

        return toDto(cost);
    }

    @Transactional(readOnly = true)
    public List<RepairCostDto> list(UUID serverId) {
        return repairCostRepo.findByServerIdOrderByRepairDateDesc(serverId)
            .stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public BigDecimal totalForServer(UUID serverId) {
        return repairCostRepo.sumByServerId(serverId);
    }

    private RepairCostDto toDto(RepairCost c) {
        return new RepairCostDto(
            c.getId(),
            c.getRepairDate(),
            c.getAmount(),
            c.getDescription(),
            c.isUnderWarranty(),
            c.getRecordedBy() != null ? c.getRecordedBy().getUsername() : null,
            c.getCreatedAt()
        );
    }
}
