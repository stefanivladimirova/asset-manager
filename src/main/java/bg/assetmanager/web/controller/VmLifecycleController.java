package bg.assetmanager.web.controller;

import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.vm.VmLifecycleService;
import bg.assetmanager.web.dto.allocation.VmDto;
import bg.assetmanager.web.dto.vm.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * М7 — VM/Container Lifecycle endpoints.
 *
 * POST /vms/{id}/lifecycle         apply START/SUSPEND/RESUME/DELETE
 * GET  /vms/{id}/lifecycle         get transition history
 * GET  /vms/{id}/metrics           get latest metrics snapshots
 * POST /vms/{id}/metrics/snapshot  generate new simulated snapshot
 * GET  /vms/{id}/container-config  get Docker config
 * PUT  /vms/{id}/container-config  set Docker config
 */
@RestController
@RequestMapping("/vms")
@RequiredArgsConstructor
public class VmLifecycleController {

    private final VmLifecycleService vmLifecycleService;

    @PostMapping("/{id}/lifecycle")
    @PreAuthorize("hasAuthority('VM_LIFECYCLE')")
    public ResponseEntity<VmDto> applyLifecycleAction(
            @PathVariable UUID id,
            @Valid @RequestBody VmLifecycleRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.ok(vmLifecycleService.applyLifecycleAction(id, request, actor));
    }

    @GetMapping("/{id}/lifecycle")
    @PreAuthorize("hasAnyAuthority('VM_VIEW', 'VM_LIFECYCLE')")
    public ResponseEntity<List<VmTransitionHistoryDto>> getTransitionHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(vmLifecycleService.getTransitionHistory(id));
    }

    @GetMapping("/{id}/metrics")
    @PreAuthorize("hasAuthority('VM_METRICS_VIEW')")
    public ResponseEntity<List<VmMetricsDto>> getMetrics(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "10") int limit) {

        return ResponseEntity.ok(vmLifecycleService.getMetricsHistory(id, limit));
    }

    @PostMapping("/{id}/metrics/snapshot")
    @PreAuthorize("hasAuthority('VM_METRICS_VIEW')")
    public ResponseEntity<VmMetricsDto> generateSnapshot(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.ok(vmLifecycleService.generateAndRecordMetrics(id, actor));
    }

    @GetMapping("/{id}/container-config")
    @PreAuthorize("hasAnyAuthority('VM_VIEW', 'VM_EDIT')")
    public ResponseEntity<ContainerConfigDto> getContainerConfig(@PathVariable UUID id) {
        return ResponseEntity.ok(vmLifecycleService.getContainerConfig(id));
    }

    @PutMapping("/{id}/container-config")
    @PreAuthorize("hasAuthority('VM_EDIT')")
    public ResponseEntity<ContainerConfigDto> setContainerConfig(
            @PathVariable UUID id,
            @Valid @RequestBody SetContainerConfigRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.ok(vmLifecycleService.setContainerConfig(id, request, actor));
    }
}
