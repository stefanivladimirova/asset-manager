package bg.assetmanager.web.controller;

import bg.assetmanager.domain.procurement.PurchaseOrderStatus;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.procurement.ProcurementService;
import bg.assetmanager.web.dto.procurement.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.PathResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/procurement")
@RequiredArgsConstructor
public class ProcurementController {

    private final ProcurementService procurementService;

    // -------------------------------------------------------
    // SUPPLIERS
    // -------------------------------------------------------

    @GetMapping("/suppliers")
    @PreAuthorize("hasAuthority('SUPPLIER_VIEW')")
    public ResponseEntity<List<SupplierDto>> listSuppliers(
            @RequestParam(defaultValue = "true") boolean activeOnly) {
        return ResponseEntity.ok(procurementService.listSuppliers(activeOnly));
    }

    @GetMapping("/suppliers/{id}")
    @PreAuthorize("hasAuthority('SUPPLIER_VIEW')")
    public ResponseEntity<SupplierDto> getSupplier(@PathVariable Long id) {
        return ResponseEntity.ok(procurementService.getSupplier(id));
    }

    @PostMapping("/suppliers")
    @PreAuthorize("hasAuthority('SUPPLIER_MANAGE')")
    public ResponseEntity<SupplierDto> createSupplier(
            @Valid @RequestBody CreateSupplierRequest req,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(procurementService.createSupplier(req, actor));
    }

    @PatchMapping("/suppliers/{id}")
    @PreAuthorize("hasAuthority('SUPPLIER_MANAGE')")
    public ResponseEntity<SupplierDto> updateSupplier(
            @PathVariable Long id,
            @RequestBody CreateSupplierRequest req,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(procurementService.updateSupplier(id, req, actor));
    }

    @DeleteMapping("/suppliers/{id}")
    @PreAuthorize("hasAuthority('SUPPLIER_MANAGE')")
    public ResponseEntity<Void> deactivateSupplier(
            @PathVariable Long id,
            @AuthenticationPrincipal User actor) {
        procurementService.deactivateSupplier(id, actor);
        return ResponseEntity.noContent().build();
    }

    // -------------------------------------------------------
    // OFFERS
    // -------------------------------------------------------

    @GetMapping("/offers")
    @PreAuthorize("hasAuthority('OFFER_VIEW')")
    public ResponseEntity<List<OfferDto>> listOffers(
            @RequestParam(required = false) UUID requestId,
            @RequestParam(required = false) Long supplierId) {
        if (requestId != null) {
            return ResponseEntity.ok(procurementService.listOffersForRequest(requestId));
        }
        if (supplierId != null) {
            return ResponseEntity.ok(procurementService.listOffersForSupplier(supplierId));
        }
        return ResponseEntity.ok(procurementService.listAllOffers());
    }

    @PostMapping("/offers")
    @PreAuthorize("hasAuthority('OFFER_MANAGE')")
    public ResponseEntity<OfferDto> createOffer(
            @Valid @RequestBody CreateOfferRequest req,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(procurementService.createOffer(req, actor));
    }

    @PostMapping("/offers/{id}/mark-preferred")
    @PreAuthorize("hasAuthority('OFFER_MANAGE')")
    public ResponseEntity<OfferDto> markPreferred(
            @PathVariable Long id,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(procurementService.markPreferred(id, actor));
    }

    @PostMapping(value = "/offers/{id}/pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('OFFER_MANAGE')")
    public ResponseEntity<OfferDto> uploadOfferPdf(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(procurementService.uploadOfferPdf(id, file, actor));
    }

    @GetMapping("/offers/{id}/pdf")
    @PreAuthorize("hasAuthority('OFFER_VIEW')")
    public ResponseEntity<PathResource> downloadOfferPdf(@PathVariable Long id) {
        Path path = procurementService.resolveOfferPdf(id);
        String filename = path.getFileName().toString();
        String contentType = filename.endsWith(".pdf") ? "application/pdf" : "application/octet-stream";
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"offer-" + id + ".pdf\"")
            .contentType(MediaType.parseMediaType(contentType))
            .body(new PathResource(path));
    }

    // -------------------------------------------------------
    // PURCHASE ORDERS
    // -------------------------------------------------------

    @GetMapping("/orders")
    @PreAuthorize("hasAuthority('ORDER_VIEW')")
    public ResponseEntity<Page<PurchaseOrderDto>> listOrders(
            @RequestParam(required = false) PurchaseOrderStatus status,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return ResponseEntity.ok(procurementService.listOrders(status, pageable));
    }

    @GetMapping("/orders/{id}")
    @PreAuthorize("hasAuthority('ORDER_VIEW')")
    public ResponseEntity<PurchaseOrderDto> getOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(procurementService.getOrder(id));
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public ResponseEntity<PurchaseOrderDto> createOrder(
            @Valid @RequestBody CreatePurchaseOrderRequest req,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(procurementService.createOrder(req, actor));
    }

    @PostMapping("/orders/{id}/approval")
    @PreAuthorize("hasAnyAuthority('ORDER_CREATE','ORDER_APPROVE_DEPT','ORDER_APPROVE_FINANCE')")
    public ResponseEntity<PurchaseOrderDto> applyApproval(
            @PathVariable UUID id,
            @Valid @RequestBody PurchaseApprovalRequest req,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(procurementService.applyApproval(id, req, actor));
    }

    @GetMapping("/orders/{id}/pdf")
    @PreAuthorize("hasAuthority('ORDER_VIEW')")
    public ResponseEntity<byte[]> downloadOrderPdf(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {
        byte[] pdf = procurementService.generateOrderPdf(id, actor);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"order-" + id + ".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdf);
    }
}
