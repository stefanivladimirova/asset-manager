package bg.assetmanager.web.controller;

import bg.assetmanager.domain.server.VmStatus;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.allocation.AllocationService;
import bg.assetmanager.web.dto.allocation.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * М5 — Resource Allocation & Access.
 *
 * GET  /vms                         list (VM_VIEW or VM_VIEW_OWN)
 * GET  /vms/mine                    list own VMs
 * GET  /vms/{id}                    get one
 * POST /vms                         create (VM_CREATE)
 * PATCH /vms/{id}                   update (VM_EDIT)
 * DELETE /vms/{id}                  soft-delete (VM_DELETE)
 * GET  /vms/{id}/access             list access grants
 * POST /vms/{id}/access             grant access
 * DELETE /vms/{id}/access/{userId}  revoke access
 * GET  /quotas/user/{userId}        get user quota
 * GET  /quotas/project/{project}    get project quota
 * POST /quotas                      set quota (QUOTA_MANAGE)
 */
@RestController
@RequiredArgsConstructor
public class AllocationController {

    private final AllocationService allocationService;

    // -------------------------------------------------------
    // VM endpoints
    // -------------------------------------------------------

    @GetMapping("/vms")
    @PreAuthorize("hasAnyAuthority('VM_VIEW', 'VM_VIEW_OWN')")
    public ResponseEntity<Page<VmDto>> listVms(
            @RequestParam(required = false) UUID physicalServerId,
            @RequestParam(required = false) VmStatus status,
            @PageableDefault(size = 20, sort = "name") Pageable pageable) {

        return ResponseEntity.ok(allocationService.listVms(physicalServerId, status, pageable));
    }

    @GetMapping("/vms/mine")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<VmDto>> listMyVms(@AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(allocationService.listMyVms(actor));
    }

    @GetMapping("/vms/{id}")
    @PreAuthorize("hasAnyAuthority('VM_VIEW', 'VM_VIEW_OWN')")
    public ResponseEntity<VmDto> getVm(@PathVariable UUID id) {
        return ResponseEntity.ok(allocationService.getVm(id));
    }

    @PostMapping("/vms")
    @PreAuthorize("hasAuthority('VM_CREATE')")
    public ResponseEntity<VmDto> createVm(
            @Valid @RequestBody CreateVmRequest request,
            @AuthenticationPrincipal User actor) {

        VmDto created = allocationService.createVm(request, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping(value = "/vms/import", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('VM_CREATE')")
    public ResponseEntity<bg.assetmanager.web.dto.server.BulkImportResult> importVms(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(allocationService.bulkImportVms(file, actor));
    }

    @PatchMapping("/vms/{id}")
    @PreAuthorize("hasAuthority('VM_EDIT')")
    public ResponseEntity<VmDto> updateVm(
            @PathVariable UUID id,
            @RequestBody UpdateVmRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.ok(allocationService.updateVm(id, request, actor));
    }

    @DeleteMapping("/vms/{id}")
    @PreAuthorize("hasAuthority('VM_DELETE')")
    public ResponseEntity<Void> deleteVm(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {

        allocationService.deleteVm(id, actor);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/servers/{serverId}/vms/resume-all")
    @PreAuthorize("hasAuthority('VM_LIFECYCLE')")
    public ResponseEntity<Void> resumeAllVms(
            @PathVariable UUID serverId,
            @AuthenticationPrincipal User actor) {

        allocationService.resumeAllVms(serverId, actor);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------
    // Access grant endpoints
    // -------------------------------------------------------

    @GetMapping("/vms/{id}/access")
    @PreAuthorize("hasAnyAuthority('VM_VIEW', 'VM_ACCESS_MANAGE')")
    public ResponseEntity<List<VmAccessGrantDto>> listAccess(@PathVariable UUID id) {
        return ResponseEntity.ok(allocationService.listVmAccess(id));
    }

    @PostMapping("/vms/{id}/access")
    @PreAuthorize("hasAuthority('VM_ACCESS_MANAGE')")
    public ResponseEntity<VmAccessGrantDto> grantAccess(
            @PathVariable UUID id,
            @Valid @RequestBody GrantAccessRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.status(HttpStatus.CREATED)
            .body(allocationService.grantVmAccess(id, request, actor));
    }

    @DeleteMapping("/vms/{id}/access/{userId}")
    @PreAuthorize("hasAuthority('VM_ACCESS_MANAGE')")
    public ResponseEntity<Void> revokeAccess(
            @PathVariable UUID id,
            @PathVariable UUID userId,
            @AuthenticationPrincipal User actor) {

        allocationService.revokeVmAccess(id, userId, actor);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------
    // Quota endpoints
    // -------------------------------------------------------

    @PostMapping("/quotas")
    @PreAuthorize("hasAuthority('QUOTA_MANAGE')")
    public ResponseEntity<QuotaDto> setQuota(
            @RequestBody SetQuotaRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.ok(allocationService.setQuota(request, actor));
    }

    @GetMapping("/quotas/user/{userId}")
    @PreAuthorize("hasAuthority('QUOTA_VIEW')")
    public ResponseEntity<QuotaDto> getQuotaForUser(@PathVariable UUID userId) {
        return ResponseEntity.ok(allocationService.getQuotaForUser(userId));
    }

    @GetMapping("/quotas/project/{project}")
    @PreAuthorize("hasAuthority('QUOTA_VIEW')")
    public ResponseEntity<QuotaDto> getQuotaForProject(@PathVariable String project) {
        return ResponseEntity.ok(allocationService.getQuotaForProject(project));
    }
}
