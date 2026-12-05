package bg.assetmanager.service.procurement;

import bg.assetmanager.domain.procurement.*;
import bg.assetmanager.domain.request.ResourceRequest;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.procurement.ProcurementOfferRepository;
import bg.assetmanager.repository.procurement.PurchaseOrderRepository;
import bg.assetmanager.repository.procurement.SupplierRepository;
import bg.assetmanager.repository.request.ResourceRequestRepository;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.service.security.MfaService;
import bg.assetmanager.web.dto.procurement.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProcurementService {

    private final SupplierRepository supplierRepo;
    private final ProcurementOfferRepository offerRepo;
    private final PurchaseOrderRepository orderRepo;
    private final ResourceRequestRepository requestRepo;
    private final AuditService auditService;
    private final MfaService mfaService;
    private final ObjectMapper objectMapper;
    private final PurchaseOrderPdfGenerator pdfGenerator;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    // -------------------------------------------------------
    // SUPPLIERS
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public List<SupplierDto> listSuppliers(boolean activeOnly) {
        List<Supplier> suppliers = activeOnly
            ? supplierRepo.findByActiveTrue()
            : supplierRepo.findAll();
        return suppliers.stream().map(this::toSupplierDto).toList();
    }

    @Transactional(readOnly = true)
    public SupplierDto getSupplier(Long id) {
        return toSupplierDto(findSupplierOrThrow(id));
    }

    @Transactional
    public SupplierDto createSupplier(CreateSupplierRequest req, User actor) {
        requirePermission(actor, "SUPPLIER_MANAGE");
        Supplier supplier = Supplier.builder()
            .name(req.name())
            .contactName(req.contactName())
            .email(req.email())
            .phone(req.phone())
            .address(req.address())
            .website(req.website())
            .notes(req.notes())
            .build();
        supplier = supplierRepo.save(supplier);
        auditService.logEvent("SUPPLIER", supplier.getId().toString(), "CREATE", actor, null, false,
            "Supplier created: " + supplier.getName());
        return toSupplierDto(supplier);
    }

    @Transactional
    public SupplierDto updateSupplier(Long id, CreateSupplierRequest req, User actor) {
        requirePermission(actor, "SUPPLIER_MANAGE");
        Supplier supplier = findSupplierOrThrow(id);
        if (req.name() != null) supplier.setName(req.name());
        if (req.contactName() != null) supplier.setContactName(req.contactName());
        if (req.email() != null) supplier.setEmail(req.email());
        if (req.phone() != null) supplier.setPhone(req.phone());
        if (req.address() != null) supplier.setAddress(req.address());
        if (req.website() != null) supplier.setWebsite(req.website());
        if (req.notes() != null) supplier.setNotes(req.notes());
        supplier = supplierRepo.save(supplier);
        auditService.logEvent("SUPPLIER", supplier.getId().toString(), "UPDATE", actor, null, false,
            "Supplier updated: " + supplier.getName());
        return toSupplierDto(supplier);
    }

    @Transactional
    public void deactivateSupplier(Long id, User actor) {
        requirePermission(actor, "SUPPLIER_MANAGE");
        Supplier supplier = findSupplierOrThrow(id);
        supplier.setActive(false);
        supplierRepo.save(supplier);
        auditService.logEvent("SUPPLIER", id.toString(), "DEACTIVATE", actor, null, false,
            "Supplier deactivated: " + supplier.getName());
    }

    // -------------------------------------------------------
    // OFFERS
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public List<OfferDto> listAllOffers() {
        return offerRepo.findAll().stream().map(this::toOfferDto).toList();
    }

    @Transactional(readOnly = true)
    public List<OfferDto> listOffersForRequest(UUID requestId) {
        return offerRepo.findByResourceRequestId(requestId).stream().map(this::toOfferDto).toList();
    }

    @Transactional(readOnly = true)
    public List<OfferDto> listOffersForSupplier(Long supplierId) {
        return offerRepo.findBySupplierId(supplierId).stream().map(this::toOfferDto).toList();
    }

    @Transactional
    public OfferDto createOffer(CreateOfferRequest req, User actor) {
        requirePermission(actor, "OFFER_MANAGE");
        Supplier supplier = findSupplierOrThrow(req.supplierId());

        ResourceRequest resourceRequest = null;
        if (req.resourceRequestId() != null) {
            resourceRequest = requestRepo.findById(req.resourceRequestId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource request not found"));
        }

        ProcurementOffer offer = ProcurementOffer.builder()
            .resourceRequest(resourceRequest)
            .supplier(supplier)
            .productName(req.productName())
            .manufacturer(req.manufacturer())
            .model(req.model())
            .specs(req.specs())
            .unitPriceExclVat(req.unitPriceExclVat())
            .vatRate(req.vatRate() != null ? req.vatRate() : new java.math.BigDecimal("20.00"))
            .deliveryPhase(req.deliveryPhase() != null ? req.deliveryPhase() : 1)
            .phaseDescription(req.phaseDescription())
            .offerValidUntil(req.offerValidUntil())
            .offerPdfUrl(req.offerPdfUrl())
            .productUrl(req.productUrl())
            .notes(req.notes())
            .createdBy(actor)
            .build();

        offer = offerRepo.save(offer);
        auditService.logEvent("OFFER", offer.getId().toString(), "CREATE", actor, null, false,
            "Offer created for supplier " + supplier.getName());
        return toOfferDto(offer);
    }

    @Transactional
    public OfferDto markPreferred(Long offerId, User actor) {
        requirePermission(actor, "OFFER_MANAGE");
        ProcurementOffer offer = findOfferOrThrow(offerId);

        if (offer.getResourceRequest() != null) {
            offerRepo.clearPreferredForRequest(offer.getResourceRequest().getId());
        }
        offer.setPreferred(true);
        offer = offerRepo.save(offer);

        auditService.logEvent("OFFER", offerId.toString(), "MARK_PREFERRED", actor, null, false,
            "Offer marked as preferred");
        return toOfferDto(offer);
    }

    @Transactional
    public OfferDto uploadOfferPdf(Long offerId, MultipartFile file, User actor) {
        requirePermission(actor, "OFFER_MANAGE");
        ProcurementOffer offer = findOfferOrThrow(offerId);

        String ext = file.getOriginalFilename() != null && file.getOriginalFilename().contains(".")
            ? file.getOriginalFilename().substring(file.getOriginalFilename().lastIndexOf('.')) : ".pdf";
        String storedName = UUID.randomUUID() + ext;

        try {
            Path dir = Paths.get(uploadDir, "offers", offerId.toString());
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(storedName));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to store offer PDF: " + e.getMessage());
        }

        offer.setOfferPdfUrl("/procurement/offers/" + offerId + "/pdf");
        offer = offerRepo.save(offer);
        auditService.logEvent("OFFER", offerId.toString(), "PDF_UPLOADED", actor, null, false, "Offer PDF uploaded");
        return toOfferDto(offer);
    }

    @Transactional(readOnly = true)
    public Path resolveOfferPdf(Long offerId) {
        ProcurementOffer offer = findOfferOrThrow(offerId);
        if (offer.getOfferPdfUrl() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No PDF attached to this offer");
        }
        Path dir = Paths.get(uploadDir, "offers", offerId.toString());
        try {
            return Files.list(dir)
                .filter(p -> !Files.isDirectory(p))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer PDF file not found"));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read offer PDF");
        }
    }

    // -------------------------------------------------------
    // PURCHASE ORDERS
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<PurchaseOrderDto> listOrders(PurchaseOrderStatus status, Pageable pageable) {
        if (status != null) {
            return orderRepo.findByStatus(status, pageable).map(this::toOrderDto);
        }
        return orderRepo.findAll(pageable).map(this::toOrderDto);
    }

    @Transactional(readOnly = true)
    public PurchaseOrderDto getOrder(UUID id) {
        return toOrderDto(findOrderOrThrow(id));
    }

    @Transactional
    public PurchaseOrderDto createOrder(CreatePurchaseOrderRequest req, User actor) {
        requirePermission(actor, "ORDER_CREATE");

        ResourceRequest resourceRequest = requestRepo.findById(req.resourceRequestId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource request not found"));
        ProcurementOffer selectedOffer = findOfferOrThrow(req.selectedOfferId());

        PurchaseOrder order = PurchaseOrder.builder()
            .resourceRequest(resourceRequest)
            .selectedOffer(selectedOffer)
            .status(PurchaseOrderStatus.DRAFT)
            .selectionRationale(req.selectionRationale())
            .expectedDeliveryDate(req.expectedDeliveryDate())
            .totalPriceExclVat(req.totalPriceExclVat() != null
                ? req.totalPriceExclVat()
                : selectedOffer.getUnitPriceExclVat())
            .budgetLine(req.budgetLine())
            .orderReference(req.orderReference())
            .notes(req.notes())
            .createdBy(actor)
            .build();

        order = orderRepo.save(order);
        auditService.logEvent("PURCHASE_ORDER", order.getId().toString(), "CREATE", actor, null, false,
            "Purchase order created by " + actor.getUsername());
        return toOrderDto(order);
    }

    @Transactional
    public PurchaseOrderDto applyApproval(UUID orderId, PurchaseApprovalRequest req, User actor) {
        PurchaseApprovalRequest.PurchaseApprovalAction action = req.action();

        if (action == PurchaseApprovalRequest.PurchaseApprovalAction.FINANCE_APPROVE) {
            if (req.totpCode() == null || req.totpCode().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "TOTP code required for FINANCE_APPROVE");
            }
            mfaService.verifyTotpOrThrow(actor.getId(), req.totpCode());
        }

        requirePermission(actor, resolveApprovalPermission(action));
        PurchaseOrder order = findOrderOrThrow(orderId);
        PurchaseOrderStatus newStatus = resolveNewStatus(order.getStatus(), action);

        order.setStatus(newStatus);
        appendApprovalHistory(order, actor, action.name(), req.reason());
        order = orderRepo.save(order);

        auditService.logChange("PURCHASE_ORDER", orderId.toString(),
            "STATUS_CHANGE", actor, null, true,
            order.getStatus().name(), newStatus.name());

        return toOrderDto(order);
    }

    @Transactional
    public byte[] generateOrderPdf(UUID orderId, User actor) {
        requirePermission(actor, "ORDER_VIEW");
        PurchaseOrder order = findOrderOrThrow(orderId);
        List<ProcurementOffer> allOffers = order.getResourceRequest() != null
            ? offerRepo.findByResourceRequestId(order.getResourceRequest().getId())
            : List.of();
        auditService.logEvent("PURCHASE_ORDER", orderId.toString(), "PDF_GENERATED", actor, null, false, null);
        return pdfGenerator.generate(order, allOffers);
    }

    public byte[] generatePdf(UUID orderId, User actor) {
        return generateOrderPdf(orderId, actor);
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private PurchaseOrderStatus resolveNewStatus(PurchaseOrderStatus current,
            PurchaseApprovalRequest.PurchaseApprovalAction action) {
        return switch (action) {
            case SUBMIT_FOR_DEPT -> {
                if (current != PurchaseOrderStatus.DRAFT)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Order must be DRAFT to submit");
                yield PurchaseOrderStatus.PENDING_DEPT_APPROVAL;
            }
            case DEPT_APPROVE -> {
                if (current != PurchaseOrderStatus.PENDING_DEPT_APPROVAL)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Order not pending dept approval. Current: " + current);
                yield PurchaseOrderStatus.DEPT_APPROVED;
            }
            case SUBMIT_FOR_FINANCE -> {
                if (current != PurchaseOrderStatus.DEPT_APPROVED)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Order must be DEPT_APPROVED");
                yield PurchaseOrderStatus.PENDING_FINANCE_APPROVAL;
            }
            case FINANCE_APPROVE -> {
                if (current != PurchaseOrderStatus.PENDING_FINANCE_APPROVAL)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Order not pending finance approval");
                yield PurchaseOrderStatus.FINANCE_APPROVED;
            }
            case DEPT_REJECT, FINANCE_REJECT -> {
                if (current == PurchaseOrderStatus.ORDERED || current == PurchaseOrderStatus.REJECTED)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot reject order in status " + current);
                yield PurchaseOrderStatus.REJECTED;
            }
            case MARK_ORDERED -> {
                if (current != PurchaseOrderStatus.FINANCE_APPROVED)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Order must be FINANCE_APPROVED to register as ordered");
                yield PurchaseOrderStatus.ORDERED;
            }
        };
    }

    private String resolveApprovalPermission(PurchaseApprovalRequest.PurchaseApprovalAction action) {
        return switch (action) {
            case SUBMIT_FOR_DEPT    -> "ORDER_CREATE";
            case DEPT_APPROVE       -> "ORDER_APPROVE_DEPT";
            case DEPT_REJECT        -> "ORDER_APPROVE_DEPT";
            case SUBMIT_FOR_FINANCE -> "ORDER_APPROVE_DEPT";
            case FINANCE_APPROVE    -> "PROCUREMENT_APPROVE";
            case FINANCE_REJECT     -> "PROCUREMENT_APPROVE";
            case MARK_ORDERED       -> "PROCUREMENT_APPROVE";
        };
    }

    private void appendApprovalHistory(PurchaseOrder order, User actor, String action, String comment) {
        try {
            List<Map<String, Object>> history = objectMapper.readValue(
                order.getApprovalHistory() != null ? order.getApprovalHistory() : "[]",
                new TypeReference<>() {});
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("timestamp", Instant.now().toString());
            entry.put("actor", actor.getUsername());
            entry.put("action", action);
            entry.put("comment", comment);
            history.add(entry);
            order.setApprovalHistory(objectMapper.writeValueAsString(history));
        } catch (Exception e) {
            log.warn("Failed to append approval history for order {}", order.getId(), e);
        }
    }

    private void requirePermission(User actor, String permission) {
        if (!actor.getAllPermissions().contains(permission)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Missing permission: " + permission);
        }
    }

    private Supplier findSupplierOrThrow(Long id) {
        return supplierRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Supplier not found: " + id));
    }

    private ProcurementOffer findOfferOrThrow(Long id) {
        return offerRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found: " + id));
    }

    private PurchaseOrder findOrderOrThrow(UUID id) {
        return orderRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Purchase order not found: " + id));
    }

    // -------------------------------------------------------
    // Mappers
    // -------------------------------------------------------

    private SupplierDto toSupplierDto(Supplier s) {
        return new SupplierDto(s.getId(), s.getName(), s.getContactName(),
            s.getEmail(), s.getPhone(), s.getAddress(), s.getWebsite(),
            s.getNotes(), s.isActive(), s.getCreatedAt());
    }

    private OfferDto toOfferDto(ProcurementOffer o) {
        boolean expired = o.getOfferValidUntil() != null
            && o.getOfferValidUntil().isBefore(java.time.LocalDate.now());
        return new OfferDto(
            o.getId(),
            o.getResourceRequest() != null ? o.getResourceRequest().getId() : null,
            o.getSupplier().getId(),
            o.getSupplier().getName(),
            o.getProductName(),
            o.getManufacturer(),
            o.getModel(),
            o.getSpecs(),
            o.getUnitPriceExclVat(),
            o.getVatRate(),
            o.totalPriceInclVat(),
            o.getDeliveryPhase(),
            o.getPhaseDescription(),
            o.getOfferValidUntil(),
            expired,
            o.getOfferPdfUrl(),
            o.getProductUrl(),
            o.isPreferred(),
            o.getNotes(),
            o.getCreatedAt()
        );
    }

    private PurchaseOrderDto toOrderDto(PurchaseOrder o) {
        String productName = o.getSelectedOffer() != null ? o.getSelectedOffer().getProductName() : null;
        String supplierName = o.getSelectedOffer() != null ? o.getSelectedOffer().getSupplier().getName() : null;
        return new PurchaseOrderDto(
            o.getId(),
            o.getResourceRequest() != null ? o.getResourceRequest().getId() : null,
            o.getSelectedOffer() != null ? o.getSelectedOffer().getId() : null,
            productName,
            supplierName,
            o.getStatus(),
            o.getSelectionRationale(),
            o.getExpectedDeliveryDate(),
            o.getTotalPriceExclVat(),
            o.getBudgetLine(),
            o.getApprovalHistory(),
            o.getReportPdfUrl(),
            o.getOrderReference(),
            o.getNotes(),
            o.getCreatedBy() != null ? o.getCreatedBy().getUsername() : null,
            o.getCreatedAt(),
            o.getUpdatedAt()
        );
    }
}
