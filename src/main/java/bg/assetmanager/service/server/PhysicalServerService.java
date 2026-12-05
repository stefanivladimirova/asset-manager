package bg.assetmanager.service.server;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.exception.InvalidStateTransitionException;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.service.lifecycle.ServerStateService;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.service.security.MfaService;
import bg.assetmanager.web.dto.server.*;
import bg.assetmanager.web.dto.server.BulkImportResult;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PhysicalServerService {

    private static final Set<ServerEvent> MFA_REQUIRED_EVENTS = Set.of(ServerEvent.DECOMMISSION);

    private final PhysicalServerRepository serverRepository;
    private final ServerStateService stateService;
    private final AuditService auditService;
    private final MfaService mfaService;
    private final InventoryNumberGenerator inventoryNumberGenerator;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    // -------------------------------------------------------
    // CREATE
    // -------------------------------------------------------

    @Transactional
    public ServerDetailResponse create(CreateServerRequest req, User actor) {
        if (serverRepository.existsByHostname(req.hostname())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Hostname already exists: " + req.hostname());
        }

        PhysicalServer server = PhysicalServer.builder()
            .hostname(req.hostname())
            .status(ServerStatus.REQUESTED)
            .manufacturer(req.manufacturer())
            .model(req.model())
            .cpuSpecs(req.cpuSpecs())
            .ramGb(req.ramGb())
            .diskSpecs(req.diskSpecs())
            .cpuCores(req.cpuCores())
            .totalDiskGb(req.totalDiskGb())
            .gpuSpecs(req.gpuSpecs())
            .psuSpecs(req.psuSpecs())
            .osHypervisor(req.osHypervisor())
            .locationAddress(req.locationAddress())
            .locationBuilding(req.locationBuilding())
            .locationRoom(req.locationRoom())
            .rackName(req.rackName())
            .rackUnit(req.rackUnit())
            .internalIp(req.internalIp())
            .publicIp(req.publicIp())
            .ipmiIp(req.ipmiIp())
            .purchaseDate(req.purchaseDate())
            .warrantyExpiryDate(req.warrantyExpiryDate())
            .purchasePriceExclVat(req.purchasePriceExclVat())
            .usefulLifeYears(req.usefulLifeYears() != null ? req.usefulLifeYears() : 5)
            .monthlyPowerCost(req.monthlyPowerCost())
            .supplierName(req.supplierName())
            .invoiceUrl(req.invoiceUrl())
            .warrantyCardUrl(req.warrantyCardUrl())
            .remoteConsoleUrl(req.remoteConsoleUrl())
            .monitoringUrl(req.monitoringUrl())
            .datasheetUrl(req.datasheetUrl())
            .notes(req.notes())
            .owner(actor)
            .build();

        server = serverRepository.save(server);

        auditService.logEvent("SERVER", server.getId().toString(),
            "CREATE", actor, null, false,
            "Server registered: " + server.getHostname());

        return toDetail(server);
    }

    // -------------------------------------------------------
    // READ
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<ServerSummaryResponse> listAll(Pageable pageable) {
        return serverRepository.findAll(pageable).map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public Page<ServerSummaryResponse> listByStatus(ServerStatus status, Pageable pageable) {
        return serverRepository.findByStatus(status, pageable).map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public ServerDetailResponse getById(UUID id) {
        return toDetail(findOrThrow(id));
    }

    // -------------------------------------------------------
    // UPDATE
    // -------------------------------------------------------

    @Transactional
    public ServerDetailResponse update(UUID id, UpdateServerRequest req, User actor) {
        PhysicalServer server = findOrThrow(id);

        // Генерираме inventory number при въвеждане на accounting number (доставка)
        if (req.accountingNumber() != null && server.getInventoryNumber() == null) {
            server.setInventoryNumber(inventoryNumberGenerator.generate());
        }

        applyUpdates(server, req);
        server = serverRepository.save(server);

        auditService.logEvent("SERVER", id.toString(),
            "UPDATE", actor, null, false, null);

        return toDetail(server);
    }

    // -------------------------------------------------------
    // LIFECYCLE TRANSITION
    // -------------------------------------------------------

    @Transactional
    public ServerDetailResponse applyTransition(UUID id, ServerTransitionRequest req,
                                                User actor, String ipAddress) {
        boolean mfaVerified = false;

        if (MFA_REQUIRED_EVENTS.contains(req.event())) {
            if (req.totpCode() == null || req.totpCode().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "TOTP code required for this operation");
            }
            mfaService.verifyTotpOrThrow(actor.getId(), req.totpCode());
            mfaVerified = true;
        }

        PhysicalServer server = stateService.applyEvent(
            id, req.event(), actor, mfaVerified, req.notes()
        );

        return toDetail(server);
    }

    // -------------------------------------------------------
    // TRANSITION HISTORY
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public List<TransitionHistoryEntry> getTransitionHistory(UUID id) {
        return stateService.getTransitionHistory(id).stream()
            .map(t -> new TransitionHistoryEntry(
                t.getId(),
                t.getFromStatus(),
                t.getToStatus(),
                ServerEvent.valueOf(t.getTriggerEvent()),
                t.getTriggeredBy() != null ? t.getTriggeredBy().getUsername() : "system",
                t.isMfaVerified(),
                t.getNotes(),
                t.getCreatedAt()
            ))
            .toList();
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private PhysicalServer findOrThrow(UUID id) {
        return serverRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + id));
    }

    private void applyUpdates(PhysicalServer s, UpdateServerRequest r) {
        if (r.manufacturer()          != null) s.setManufacturer(r.manufacturer());
        if (r.model()                  != null) s.setModel(r.model());
        if (r.cpuSpecs()               != null) s.setCpuSpecs(r.cpuSpecs());
        if (r.ramGb()                  != null) s.setRamGb(r.ramGb());
        if (r.diskSpecs()              != null) s.setDiskSpecs(r.diskSpecs());
        if (r.cpuCores()               != null) s.setCpuCores(r.cpuCores());
        if (r.totalDiskGb()            != null) s.setTotalDiskGb(r.totalDiskGb());
        if (r.gpuSpecs()               != null) s.setGpuSpecs(r.gpuSpecs());
        if (r.psuSpecs()               != null) s.setPsuSpecs(r.psuSpecs());
        if (r.osHypervisor()           != null) s.setOsHypervisor(r.osHypervisor());
        if (r.locationAddress()        != null) s.setLocationAddress(r.locationAddress());
        if (r.locationBuilding()       != null) s.setLocationBuilding(r.locationBuilding());
        if (r.locationRoom()           != null) s.setLocationRoom(r.locationRoom());
        if (r.rackName()               != null) s.setRackName(r.rackName());
        if (r.rackUnit()               != null) s.setRackUnit(r.rackUnit());
        if (r.internalIp()             != null) s.setInternalIp(r.internalIp());
        if (r.publicIp()               != null) s.setPublicIp(r.publicIp());
        if (r.ipmiIp()                 != null) s.setIpmiIp(r.ipmiIp());
        if (r.purchaseDate()           != null) s.setPurchaseDate(r.purchaseDate());
        if (r.warrantyExpiryDate()     != null) s.setWarrantyExpiryDate(r.warrantyExpiryDate());
        if (r.purchasePriceExclVat()   != null) s.setPurchasePriceExclVat(r.purchasePriceExclVat());
        if (r.usefulLifeYears()        != null) s.setUsefulLifeYears(r.usefulLifeYears());
        if (r.monthlyPowerCost()       != null) s.setMonthlyPowerCost(r.monthlyPowerCost());
        if (r.supplierName()           != null) s.setSupplierName(r.supplierName());
        if (r.serialNumber()           != null) s.setSerialNumber(r.serialNumber());
        if (r.accountingNumber()       != null) s.setAccountingNumber(r.accountingNumber());
        if (r.invoiceUrl()             != null) s.setInvoiceUrl(r.invoiceUrl());
        if (r.warrantyCardUrl()        != null) s.setWarrantyCardUrl(r.warrantyCardUrl());
        if (r.remoteConsoleUrl()       != null) s.setRemoteConsoleUrl(r.remoteConsoleUrl());
        if (r.monitoringUrl()          != null) s.setMonitoringUrl(r.monitoringUrl());
        if (r.datasheetUrl()           != null) s.setDatasheetUrl(r.datasheetUrl());
        if (r.notes()                  != null) s.setNotes(r.notes());
    }

    // -------------------------------------------------------
    // BULK IMPORT
    // -------------------------------------------------------

    public BulkImportResult bulkImport(org.springframework.web.multipart.MultipartFile file, User actor) {
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        boolean isCsv = name.endsWith(".csv") || (file.getContentType() != null && file.getContentType().contains("csv"));
        try {
            List<CreateServerRequest> rows = isCsv ? parseCsvServers(file) : parseJsonServers(file);
            int created = 0, skipped = 0;
            List<bg.assetmanager.web.dto.server.BulkImportResult.RowError> errors = new java.util.ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                try {
                    create(rows.get(i), actor);
                    created++;
                } catch (Exception e) {
                    if (e instanceof ResponseStatusException rse && rse.getStatusCode() == HttpStatus.CONFLICT) {
                        skipped++;
                    } else {
                        errors.add(new bg.assetmanager.web.dto.server.BulkImportResult.RowError(i + 1, e.getMessage()));
                    }
                }
            }
            return new BulkImportResult(created, skipped, errors);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Failed to parse import file: " + e.getMessage());
        }
    }

    private List<CreateServerRequest> parseJsonServers(org.springframework.web.multipart.MultipartFile file) throws Exception {
        return objectMapper.readValue(file.getInputStream(),
            objectMapper.getTypeFactory().constructCollectionType(List.class, CreateServerRequest.class));
    }

    private List<CreateServerRequest> parseCsvServers(org.springframework.web.multipart.MultipartFile file) throws Exception {
        List<CreateServerRequest> result = new java.util.ArrayList<>();
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(file.getInputStream()))) {
            String header = reader.readLine();
            if (header == null) return result;
            String[] cols = header.split(",");
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] vals = parseCsvLine(line);
                java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
                for (int i = 0; i < cols.length && i < vals.length; i++) m.put(cols[i].trim(), vals[i].trim());
                result.add(new CreateServerRequest(
                    m.get("hostname"),
                    m.get("manufacturer"), m.get("model"), m.get("cpuSpecs"),
                    parseInt(m.get("ramGb")), m.get("diskSpecs"), parseInt(m.get("cpuCores")), parseInt(m.get("totalDiskGb")),
                    m.get("gpuSpecs"), m.get("psuSpecs"), m.get("osHypervisor"),
                    m.get("locationAddress"), m.get("locationBuilding"), m.get("locationRoom"),
                    m.get("rackName"), m.get("rackUnit"),
                    m.get("internalIp"), m.get("publicIp"), m.get("ipmiIp"),
                    parseDate(m.get("purchaseDate")), parseDate(m.get("warrantyExpiryDate")),
                    parseBigDecimal(m.get("purchasePriceExclVat")), parseInt(m.get("usefulLifeYears")),
                    parseBigDecimal(m.get("monthlyPowerCost")), m.get("supplierName"),
                    m.get("invoiceUrl"), m.get("warrantyCardUrl"), m.get("remoteConsoleUrl"),
                    m.get("monitoringUrl"), m.get("datasheetUrl"), m.get("notes")
                ));
            }
        }
        return result;
    }

    private static String[] parseCsvLine(String line) {
        java.util.List<String> tokens = new java.util.ArrayList<>();
        boolean inQuote = false;
        StringBuilder sb = new StringBuilder();
        for (char c : line.toCharArray()) {
            if (c == '"') { inQuote = !inQuote; }
            else if (c == ',' && !inQuote) { tokens.add(sb.toString()); sb.setLength(0); }
            else { sb.append(c); }
        }
        tokens.add(sb.toString());
        return tokens.toArray(new String[0]);
    }

    private static Integer parseInt(String s) {
        if (s == null || s.isBlank()) return null;
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static java.math.BigDecimal parseBigDecimal(String s) {
        if (s == null || s.isBlank()) return null;
        try { return new java.math.BigDecimal(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static java.time.LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return java.time.LocalDate.parse(s.trim()); } catch (Exception e) { return null; }
    }

    // -------------------------------------------------------
    // Mapping → DTO (амортизацията се изчислява динамично)
    // -------------------------------------------------------

    // -------------------------------------------------------
    // PICTURE
    // -------------------------------------------------------

    @Transactional
    public void uploadPicture(UUID serverId, MultipartFile file, User actor) {
        PhysicalServer server = serverRepository.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Server not found: " + serverId));

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "picture";
        String ext = originalName.contains(".") ? originalName.substring(originalName.lastIndexOf('.')) : "";
        String storedName = serverId + "_" + UUID.randomUUID() + ext;

        try {
            Path dir = Paths.get(uploadDir, "server-pictures");
            Files.createDirectories(dir);
            // delete old picture file if present
            if (server.getPictureUrl() != null) {
                Files.deleteIfExists(dir.resolve(server.getPictureUrl()));
            }
            file.transferTo(dir.resolve(storedName));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "Failed to store picture: " + e.getMessage());
        }

        server.setPictureUrl(storedName);
        serverRepository.save(server);
        auditService.logEvent("SERVER", serverId.toString(), "PICTURE_UPLOADED", actor, null, false,
            "Picture uploaded: " + originalName);
    }

    public ResponseEntity<Resource> servePicture(UUID serverId) {
        PhysicalServer server = serverRepository.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Server not found"));
        if (server.getPictureUrl() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No picture");
        }
        try {
            // Support both legacy "/uploads/server-pictures/filename" and new plain "filename"
            String fileName = server.getPictureUrl();
            if (fileName.contains("/")) fileName = Paths.get(fileName).getFileName().toString();
            Path file = Paths.get(uploadDir, "server-pictures", fileName).toAbsolutePath().normalize();
            Resource resource = new UrlResource(file.toUri());
            if (!resource.exists()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
            String contentType = Files.probeContentType(file);
            if (contentType == null) contentType = "application/octet-stream";
            return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .contentType(MediaType.parseMediaType(contentType))
                .body(resource);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read file");
        }
    }

    @Transactional
    public void deletePicture(UUID serverId, User actor) {
        PhysicalServer server = serverRepository.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Server not found: " + serverId));

        if (server.getPictureUrl() != null) {
            try {
                Files.deleteIfExists(Paths.get(uploadDir, "server-pictures", server.getPictureUrl()));
            } catch (IOException ignored) {}
            server.setPictureUrl(null);
            serverRepository.save(server);
            auditService.logEvent("SERVER", serverId.toString(), "PICTURE_DELETED", actor, null, false, null);
        }
    }

    // -------------------------------------------------------
    // PRIVATE HELPERS
    // -------------------------------------------------------

    private ServerDetailResponse toDetail(PhysicalServer s) {
        DepreciationResult dep = calculateDepreciation(s);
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
            dep.annualDepreciation(), dep.currentBookValue(),
            warrantyExpired,
            s.getInvoiceUrl(), s.getWarrantyCardUrl(), s.getRemoteConsoleUrl(),
            s.getMonitoringUrl(), s.getDatasheetUrl(),
            s.getPictureUrl() != null ? "/api/servers/" + s.getId() + "/picture" : null,
            s.getNotes(), s.getCreatedAt(), s.getUpdatedAt()
        );
    }

    private ServerSummaryResponse toSummary(PhysicalServer s) {
        boolean warrantyExpired = s.getWarrantyExpiryDate() != null
            && s.getWarrantyExpiryDate().isBefore(LocalDate.now());
        return new ServerSummaryResponse(
            s.getId(), s.getHostname(), s.getInventoryNumber(), s.getStatus(),
            s.getManufacturer(), s.getModel(), s.getRamGb(), s.getCpuCores(), s.getTotalDiskGb(),
            s.getLocationBuilding(), s.getLocationRoom(),
            warrantyExpired, s.getCreatedAt()
        );
    }

    /**
     * Линеен модел на амортизация — изчислява се при зареждане, не се съхранява.
     * МП изискване: "Не съхранявай текущата балансова стойност като статична стойност."
     */
    private DepreciationResult calculateDepreciation(PhysicalServer server) {
        if (server.getPurchasePriceExclVat() == null
                || server.getPurchaseDate() == null
                || server.getUsefulLifeYears() == null
                || server.getUsefulLifeYears() <= 0) {
            return new DepreciationResult(null, null);
        }

        BigDecimal price = server.getPurchasePriceExclVat();
        int lifeYears = server.getUsefulLifeYears();

        BigDecimal annualDepreciation = price
            .divide(BigDecimal.valueOf(lifeYears), 2, RoundingMode.HALF_UP);

        long daysSincePurchase = ChronoUnit.DAYS.between(server.getPurchaseDate(), LocalDate.now());
        BigDecimal yearsElapsed = BigDecimal.valueOf(daysSincePurchase)
            .divide(BigDecimal.valueOf(365), 4, RoundingMode.HALF_UP);

        BigDecimal accumulated = annualDepreciation.multiply(yearsElapsed)
            .setScale(2, RoundingMode.HALF_UP);

        BigDecimal bookValue = price.subtract(accumulated).max(BigDecimal.ZERO);

        return new DepreciationResult(annualDepreciation, bookValue);
    }

    private record DepreciationResult(BigDecimal annualDepreciation, BigDecimal currentBookValue) {}
}
