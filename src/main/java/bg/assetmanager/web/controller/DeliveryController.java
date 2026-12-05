package bg.assetmanager.web.controller;

import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.server.DeliveryService;
import bg.assetmanager.web.dto.server.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * М4 — Delivery & Installation endpoints.
 *
 * POST /servers/{id}/delivery      ORDERED   → DELIVERED
 * POST /servers/{id}/installation  DELIVERED → INSTALLED
 * POST /servers/{id}/activation    INSTALLED → ACTIVE
 * GET  /servers/{id}/documents
 * GET  /servers/{id}/hardware-history
 */
@RestController
@RequestMapping("/servers")
@RequiredArgsConstructor
public class DeliveryController {

    private final DeliveryService deliveryService;

    @PostMapping("/{id}/delivery")
    @PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
    public ResponseEntity<ServerDetailResponse> recordDelivery(
            @PathVariable UUID id,
            @Valid @RequestBody RecordDeliveryRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.ok(deliveryService.recordDelivery(id, request, actor));
    }

    @PostMapping("/{id}/installation")
    @PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
    public ResponseEntity<ServerDetailResponse> recordInstallation(
            @PathVariable UUID id,
            @RequestBody RecordInstallationRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.ok(deliveryService.recordInstallation(id, request, actor));
    }

    @PostMapping("/{id}/activation")
    @PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
    public ResponseEntity<ServerDetailResponse> activate(
            @PathVariable UUID id,
            @RequestBody(required = false) ActivationRequest request,
            @AuthenticationPrincipal User actor) {

        String notes = request != null ? request.notes() : null;
        return ResponseEntity.ok(deliveryService.activate(id, notes, actor));
    }

    @GetMapping("/{id}/documents")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public ResponseEntity<List<DeliveryDocumentDto>> getDocuments(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getDocuments(id));
    }

    @GetMapping("/{id}/hardware-history")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public ResponseEntity<List<HardwareHistoryDto>> getHardwareHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(deliveryService.getHardwareHistory(id));
    }
}
