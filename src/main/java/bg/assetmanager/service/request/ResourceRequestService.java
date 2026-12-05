package bg.assetmanager.service.request;

import bg.assetmanager.domain.request.RequestStatus;
import bg.assetmanager.domain.request.ResourceRequest;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.request.ResourceRequestRepository;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.request.*;
import bg.assetmanager.web.dto.request.ApprovalActionDto.ApprovalAction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceRequestService {

    private final ResourceRequestRepository requestRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    // -------------------------------------------------------
    // CREATE
    // -------------------------------------------------------

    @Transactional
    public RequestDetailDto create(CreateRequestDto dto, User actor) {
        ResourceRequest request = ResourceRequest.builder()
            .requester(actor)
            .department(dto.department() != null ? dto.department() : actor.getDepartment())
            .purpose(dto.purpose())
            .requiredCpu(dto.requiredCpu())
            .requiredRamGb(dto.requiredRamGb())
            .requiredDiskGb(dto.requiredDiskGb())
            .expectedUsers(dto.expectedUsers())
            .priority(dto.priority())
            .justification(dto.justification())
            .periodStart(dto.periodStart())
            .periodEnd(dto.periodEnd())
            .status(RequestStatus.SUBMITTED)
            .build();

        request.setContentHash(computeHash(request));
        request = requestRepository.save(request);

        auditService.logEvent("REQUEST", request.getId().toString(),
            "CREATE", actor, null, false,
            "Resource request submitted by " + actor.getUsername());

        return toDetail(request);
    }

    // -------------------------------------------------------
    // READ
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<RequestSummaryDto> listAll(RequestStatus status, Pageable pageable) {
        return requestRepository.findAllFiltered(status, pageable).map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public Page<RequestSummaryDto> listMine(User actor, Pageable pageable) {
        return requestRepository.findByRequesterId(actor.getId(), pageable).map(this::toSummary);
    }

    @Transactional(readOnly = true)
    public RequestDetailDto getById(UUID id, User actor) {
        ResourceRequest req = findOrThrow(id);
        // Студент/Teacher виждат само своите заявки
        boolean isOwner = req.getRequester().getId().equals(actor.getId());
        boolean canViewAll = actor.getAllPermissions().contains("REQUEST_VIEW_ALL");
        if (!isOwner && !canViewAll) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        return toDetail(req);
    }

    // -------------------------------------------------------
    // APPROVAL WORKFLOW
    // -------------------------------------------------------

    @Transactional
    public RequestDetailDto applyAction(UUID id, ApprovalActionDto dto, User actor) {
        ResourceRequest req = findOrThrow(id);

        validateActionPermission(dto.action(), actor);
        validateTransition(req.getStatus(), dto.action());

        RequestStatus newStatus = switch (dto.action()) {
            case START_REVIEW -> RequestStatus.REVIEWING;
            case APPROVE      -> RequestStatus.APPROVED;
            case REJECT       -> RequestStatus.REJECTED;
        };

        req.setStatus(newStatus);
        appendApprovalHistory(req, actor, dto.action(), dto.reason());
        req = requestRepository.save(req);

        auditService.logChange("REQUEST", id.toString(),
            "STATUS_CHANGE", actor, null, false,
            req.getStatus().name(), newStatus.name());

        return toDetail(req);
    }

    @Transactional
    public void fulfillRequest(UUID requestId) {
        requestRepository.findById(requestId).ifPresent(req -> {
            if (req.getStatus() == RequestStatus.APPROVED) {
                req.setStatus(RequestStatus.FULFILLED);
                requestRepository.save(req);
            }
        });
    }

    // -------------------------------------------------------
    // EXPORT (МП: machine-readable CSV/JSON с checksum)
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public RequestExportDto exportAsJson(UUID id, User actor) {
        ResourceRequest req = findOrThrow(id);
        boolean isOwner = req.getRequester().getId().equals(actor.getId());
        boolean canViewAll = actor.getAllPermissions().contains("REQUEST_VIEW_ALL");
        if (!isOwner && !canViewAll) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }

        Map<String, Object> data = buildExportMap(req);
        String json;
        try {
            json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data);
        } catch (Exception e) {
            throw new RuntimeException("Export serialization failed", e);
        }

        String checksum = sha256Hex(json);
        return new RequestExportDto(json, checksum, req.getContentHash());
    }

    @Transactional(readOnly = true)
    public String exportAsCsv(UUID id, User actor) {
        ResourceRequest req = findOrThrow(id);
        boolean isOwner = req.getRequester().getId().equals(actor.getId());
        boolean canViewAll = actor.getAllPermissions().contains("REQUEST_VIEW_ALL");
        if (!isOwner && !canViewAll) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }

        return buildCsv(req);
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private ResourceRequest findOrThrow(UUID id) {
        return requestRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Request not found: " + id));
    }

    private void validateActionPermission(ApprovalAction action, User actor) {
        Set<String> perms = actor.getAllPermissions();
        boolean allowed = switch (action) {
            case START_REVIEW -> perms.contains("REQUEST_APPROVE_DEPT")
                              || perms.contains("REQUEST_VIEW_ALL");
            case APPROVE      -> perms.contains("REQUEST_APPROVE_DEPT");
            case REJECT       -> perms.contains("REQUEST_APPROVE_DEPT");
        };
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Insufficient permissions for action: " + action);
        }
    }

    private void validateTransition(RequestStatus current, ApprovalAction action) {
        boolean valid = switch (action) {
            case START_REVIEW -> current == RequestStatus.SUBMITTED;
            case APPROVE      -> current == RequestStatus.REVIEWING;
            case REJECT       -> current == RequestStatus.SUBMITTED
                              || current == RequestStatus.REVIEWING;
        };
        if (!valid) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                String.format("Cannot apply '%s' to request in status '%s'", action, current));
        }
    }

    private void appendApprovalHistory(ResourceRequest req, User actor,
                                       ApprovalAction action, String reason) {
        try {
            List<Map<String, Object>> history = objectMapper.readValue(
                req.getApprovalHistory(),
                new TypeReference<>() {}
            );
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("action", action.name());
            entry.put("actor", actor.getUsername());
            entry.put("reason", reason);
            entry.put("timestamp", Instant.now().toString());
            history.add(entry);
            req.setApprovalHistory(objectMapper.writeValueAsString(history));
        } catch (Exception e) {
            log.warn("Failed to update approval history for request {}", req.getId(), e);
        }
    }

    private Map<String, Object> buildExportMap(ResourceRequest r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("requester", r.getRequester().getUsername());
        m.put("department", r.getDepartment());
        m.put("purpose", r.getPurpose());
        m.put("requiredCpu", r.getRequiredCpu());
        m.put("requiredRamGb", r.getRequiredRamGb());
        m.put("requiredDiskGb", r.getRequiredDiskGb());
        m.put("expectedUsers", r.getExpectedUsers());
        m.put("priority", r.getPriority());
        m.put("justification", r.getJustification());
        m.put("periodStart", r.getPeriodStart());
        m.put("periodEnd", r.getPeriodEnd());
        m.put("status", r.getStatus());
        m.put("contentHash", r.getContentHash());
        m.put("createdAt", r.getCreatedAt());
        return m;
    }

    private String buildCsv(ResourceRequest r) {
        String header = "id,requester,department,purpose,requiredCpu,requiredRamGb," +
                        "requiredDiskGb,expectedUsers,priority,status,periodStart,periodEnd,createdAt,contentHash";
        String row = String.join(",",
            q(r.getId()), q(r.getRequester().getUsername()), q(r.getDepartment()),
            q(r.getPurpose()), q(r.getRequiredCpu()), q(r.getRequiredRamGb()),
            q(r.getRequiredDiskGb()), q(r.getExpectedUsers()), q(r.getPriority()),
            q(r.getStatus()), q(r.getPeriodStart()), q(r.getPeriodEnd()),
            q(r.getCreatedAt()), q(r.getContentHash())
        );
        return header + "\n" + row;
    }

    private String q(Object v) {
        if (v == null) return "";
        String s = v.toString().replace("\"", "\"\"");
        return s.contains(",") || s.contains("\"") || s.contains("\n")
            ? "\"" + s + "\"" : s;
    }

    // SHA-256 хеш — изчислява се от съдържанието при създаване
    String computeHash(ResourceRequest r) {
        String content = String.join("|",
            safe(r.getPurpose()), safe(r.getDepartment()),
            safe(r.getRequiredCpu()), safe(r.getRequiredRamGb()),
            safe(r.getRequiredDiskGb()), safe(r.getExpectedUsers()),
            safe(r.getPriority()), safe(r.getPeriodStart()), safe(r.getPeriodEnd())
        );
        return sha256Hex(content);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    private String safe(Object v) {
        return v == null ? "" : v.toString();
    }

    // -------------------------------------------------------
    // Mapping
    // -------------------------------------------------------

    private RequestDetailDto toDetail(ResourceRequest r) {
        Object approvalHistoryParsed;
        try {
            approvalHistoryParsed = objectMapper.readValue(
                r.getApprovalHistory(), new TypeReference<List<Map<String, Object>>>() {}
            );
        } catch (Exception e) {
            approvalHistoryParsed = List.of();
        }

        return new RequestDetailDto(
            r.getId(),
            r.getRequester().getUsername(),
            r.getRequester().getFullName(),
            r.getDepartment(),
            r.getPurpose(),
            r.getRequiredCpu(), r.getRequiredRamGb(), r.getRequiredDiskGb(),
            r.getExpectedUsers(), r.getPriority(), r.getJustification(),
            r.getPeriodStart(), r.getPeriodEnd(),
            r.getStatus(), r.getContentHash(),
            approvalHistoryParsed,
            r.getCreatedAt(), r.getUpdatedAt()
        );
    }

    private RequestSummaryDto toSummary(ResourceRequest r) {
        return new RequestSummaryDto(
            r.getId(),
            r.getRequester().getUsername(),
            r.getRequester().getFullName(),
            r.getDepartment(),
            r.getPurpose(),
            r.getRequiredCpu(),
            r.getRequiredRamGb(),
            r.getRequiredDiskGb(),
            r.getExpectedUsers(),
            r.getPriority(),
            r.getJustification(),
            r.getStatus(),
            r.getPeriodStart(),
            r.getPeriodEnd(),
            r.getCreatedAt()
        );
    }
}
