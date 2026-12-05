package bg.assetmanager.web.controller;

import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.repair.RepairCostService;
import bg.assetmanager.web.dto.repair.RecordRepairCostRequest;
import bg.assetmanager.web.dto.repair.RepairCostDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class RepairCostController {

    private final RepairCostService repairCostService;

    @GetMapping("/servers/{serverId}/repair-costs")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public ResponseEntity<List<RepairCostDto>> list(@PathVariable UUID serverId) {
        return ResponseEntity.ok(repairCostService.list(serverId));
    }

    @PostMapping("/servers/{serverId}/repair-costs")
    @PreAuthorize("hasAuthority('SERVER_EDIT')")
    public ResponseEntity<RepairCostDto> record(
            @PathVariable UUID serverId,
            @Valid @RequestBody RecordRepairCostRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.status(HttpStatus.CREATED)
            .body(repairCostService.record(serverId, request, actor));
    }
}
