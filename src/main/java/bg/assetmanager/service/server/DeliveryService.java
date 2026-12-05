package bg.assetmanager.service.server;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.server.DeliveryDocumentRepository;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.ServerHardwareHistoryRepository;
import bg.assetmanager.service.lifecycle.ServerStateService;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.server.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * М4 — Delivery & Installation.
 *
 * Три стъпки в жизнения цикъл:
 *   1. recordDelivery    ORDERED   → DELIVERED  (inventory number, hardware snapshot, документи)
 *   2. recordInstallation DELIVERED → INSTALLED (местоположение, мрежа, OS)
 *   3. activate          INSTALLED → ACTIVE
 */
@Service
@RequiredArgsConstructor
public class DeliveryService {

    private final PhysicalServerRepository serverRepo;
    private final DeliveryDocumentRepository docRepo;
    private final ServerHardwareHistoryRepository hwHistoryRepo;
    private final ServerStateService stateService;
    private final InventoryNumberGenerator inventoryNumberGenerator;
    private final AuditService auditService;

    // -------------------------------------------------------
    // 1. ORDERED → DELIVERED
    // -------------------------------------------------------

    @Transactional
    public ServerDetailResponse recordDelivery(UUID serverId, RecordDeliveryRequest req, User actor) {
        PhysicalServer server = findOrThrow(serverId);

        if (server.getStatus() != ServerStatus.ORDERED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Server must be ORDERED to record delivery. Current: " + server.getStatus());
        }

        // Присвояваме inventory number само ако все още не е зададен
        if (server.getInventoryNumber() == null) {
            server.setInventoryNumber(inventoryNumberGenerator.generate());
        }

        // Финансово-идентификационни данни
        if (req.serialNumber()         != null) server.setSerialNumber(req.serialNumber());
        if (req.accountingNumber()     != null) server.setAccountingNumber(req.accountingNumber());
        if (req.purchaseDate()         != null) server.setPurchaseDate(req.purchaseDate());
        if (req.warrantyExpiryDate()   != null) server.setWarrantyExpiryDate(req.warrantyExpiryDate());
        if (req.purchasePriceExclVat() != null) server.setPurchasePriceExclVat(req.purchasePriceExclVat());
        if (req.usefulLifeYears()      != null) server.setUsefulLifeYears(req.usefulLifeYears());
        if (req.supplierName()         != null) server.setSupplierName(req.supplierName());

        // Технически характеристики
        if (req.manufacturer()  != null) server.setManufacturer(req.manufacturer());
        if (req.model()         != null) server.setModel(req.model());
        if (req.cpuSpecs()      != null) server.setCpuSpecs(req.cpuSpecs());
        if (req.ramGb()         != null) server.setRamGb(req.ramGb());
        if (req.diskSpecs()     != null) server.setDiskSpecs(req.diskSpecs());
        if (req.gpuSpecs()      != null) server.setGpuSpecs(req.gpuSpecs());
        if (req.psuSpecs()      != null) server.setPsuSpecs(req.psuSpecs());

        // Местоположение при приемане
        if (req.locationBuilding() != null) server.setLocationBuilding(req.locationBuilding());
        if (req.locationRoom()     != null) server.setLocationRoom(req.locationRoom());

        server = serverRepo.save(server);

        // Snapshot на хардуера — Event Sourcing lite (МП изискване)
        recordInitialHardwareSnapshot(server, actor);

        // Прикачване на документи
        if (req.documents() != null) {
            attachDocuments(server, req.documents(), actor);
        }

        // State Machine: ORDERED → DELIVERED
        server = stateService.applyEvent(serverId, ServerEvent.DELIVER, actor, false,
            "Delivery recorded. Inventory: " + server.getInventoryNumber());

        auditService.logEvent("SERVER", serverId.toString(), "DELIVERY_RECORDED", actor, null, false,
            "Inventory number assigned: " + server.getInventoryNumber());

        return toDetail(server);
    }

    // -------------------------------------------------------
    // 2. DELIVERED → INSTALLED
    // -------------------------------------------------------

    @Transactional
    public ServerDetailResponse recordInstallation(UUID serverId, RecordInstallationRequest req, User actor) {
        PhysicalServer server = findOrThrow(serverId);

        if (server.getStatus() != ServerStatus.DELIVERED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Server must be DELIVERED to record installation. Current: " + server.getStatus());
        }

        // Финализираме местоположение и мрежа
        if (req.locationAddress()  != null) server.setLocationAddress(req.locationAddress());
        if (req.locationBuilding() != null) server.setLocationBuilding(req.locationBuilding());
        if (req.locationRoom()     != null) server.setLocationRoom(req.locationRoom());
        if (req.rackName()         != null) server.setRackName(req.rackName());
        if (req.rackUnit()         != null) server.setRackUnit(req.rackUnit());
        if (req.internalIp()       != null) server.setInternalIp(req.internalIp());
        if (req.ipmiIp()           != null) server.setIpmiIp(req.ipmiIp());
        if (req.osHypervisor()     != null) server.setOsHypervisor(req.osHypervisor());
        if (req.remoteConsoleUrl() != null) server.setRemoteConsoleUrl(req.remoteConsoleUrl());
        if (req.monitoringUrl()    != null) server.setMonitoringUrl(req.monitoringUrl());
        if (req.notes()            != null) server.setNotes(req.notes());

        serverRepo.save(server);

        // State Machine: DELIVERED → INSTALLED
        server = stateService.applyEvent(serverId, ServerEvent.INSTALL, actor, false,
            req.notes() != null ? req.notes() : "Installation recorded");

        auditService.logEvent("SERVER", serverId.toString(), "INSTALLATION_RECORDED", actor, null, false,
            "Installed at: " + server.getLocationBuilding() + "/" + server.getLocationRoom());

        return toDetail(server);
    }

    // -------------------------------------------------------
    // 3. INSTALLED → ACTIVE
    // -------------------------------------------------------

    @Transactional
    public ServerDetailResponse activate(UUID serverId, String notes, User actor) {
        PhysicalServer server = findOrThrow(serverId);

        if (server.getStatus() != ServerStatus.INSTALLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Server must be INSTALLED to activate. Current: " + server.getStatus());
        }

        server = stateService.applyEvent(serverId, ServerEvent.ACTIVATE, actor, false,
            notes != null ? notes : "Server activated");

        auditService.logEvent("SERVER", serverId.toString(), "ACTIVATED", actor, null, false,
            "Server is now ACTIVE: " + server.getHostname());

        return toDetail(server);
    }

    // -------------------------------------------------------
    // READ
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public List<DeliveryDocumentDto> getDocuments(UUID serverId) {
        findOrThrow(serverId);
        return docRepo.findByServerId(serverId).stream()
            .map(DeliveryDocumentDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<HardwareHistoryDto> getHardwareHistory(UUID serverId) {
        findOrThrow(serverId);
        return hwHistoryRepo.findByServerIdOrderByPerformedAtAsc(serverId).stream()
            .map(HardwareHistoryDto::from)
            .toList();
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private void recordInitialHardwareSnapshot(PhysicalServer server, User actor) {
        Instant now = Instant.now();

        if (server.getCpuSpecs()  != null) save(server, "INITIAL", "CPU",          null, server.getCpuSpecs(),  actor, now);
        if (server.getRamGb()     != null) save(server, "INITIAL", "RAM",          null, server.getRamGb() + " GB", actor, now);
        if (server.getDiskSpecs() != null) save(server, "INITIAL", "DISK",         null, server.getDiskSpecs(), actor, now);
        if (server.getGpuSpecs()  != null) save(server, "INITIAL", "GPU",          null, server.getGpuSpecs(),  actor, now);
        if (server.getPsuSpecs()  != null) save(server, "INITIAL", "PSU",          null, server.getPsuSpecs(),  actor, now);
        if (server.getPurchasePriceExclVat() != null)
            save(server, "INITIAL", "PURCHASE_PRICE", null,
                server.getPurchasePriceExclVat().toPlainString(), actor, now);
    }

    private void save(PhysicalServer server, String changeType, String component,
                      String oldValue, String newValue, User actor, Instant performedAt) {
        hwHistoryRepo.save(ServerHardwareHistory.builder()
            .server(server)
            .changeType(changeType)
            .component(component)
            .oldValue(oldValue)
            .newValue(newValue)
            .performedBy(actor)
            .performedAt(performedAt)
            .build());
    }

    private void attachDocuments(PhysicalServer server,
            List<RecordDeliveryRequest.DocumentAttachment> docs, User actor) {
        for (RecordDeliveryRequest.DocumentAttachment d : docs) {
            docRepo.save(DeliveryDocument.builder()
                .server(server)
                .docType(d.docType())
                .fileUrl(d.fileUrl())
                .description(d.description())
                .uploadedBy(actor)
                .build());
        }
    }

    private PhysicalServer findOrThrow(UUID id) {
        return serverRepo.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + id));
    }

    private ServerDetailResponse toDetail(PhysicalServer s) {
        boolean warrantyExpired = s.getWarrantyExpiryDate() != null
            && s.getWarrantyExpiryDate().isBefore(LocalDate.now());
        return new ServerDetailResponse(
            s.getId(), s.getHostname(), s.getInventoryNumber(), s.getAccountingNumber(),
            s.getSerialNumber(), s.getStatus(),
            s.getManufacturer(), s.getModel(), s.getCpuSpecs(), s.getRamGb(),
            s.getDiskSpecs(), s.getCpuCores(), s.getTotalDiskGb(),
            s.getGpuSpecs(), s.getPsuSpecs(), s.getOsHypervisor(),
            s.getLocationAddress(), s.getLocationBuilding(), s.getLocationRoom(),
            s.getRackName(), s.getRackUnit(),
            s.getInternalIp(), s.getPublicIp(), s.getIpmiIp(),
            s.getPurchaseDate(), s.getWarrantyExpiryDate(),
            s.getPurchasePriceExclVat(), s.getUsefulLifeYears(), s.getMonthlyPowerCost(),
            s.getSupplierName(),
            null, null, // depreciation computed dynamically by PhysicalServerService
            warrantyExpired,
            s.getInvoiceUrl(), s.getWarrantyCardUrl(), s.getRemoteConsoleUrl(),
            s.getMonitoringUrl(), s.getDatasheetUrl(), s.getPictureUrl(),
            s.getNotes(), s.getCreatedAt(), s.getUpdatedAt()
        );
    }
}
