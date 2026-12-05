package bg.assetmanager.web.controller;

import bg.assetmanager.domain.request.RequestStatus;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.request.ResourceRequestService;
import bg.assetmanager.web.dto.request.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/requests")
@RequiredArgsConstructor
public class ResourceRequestController {

    private final ResourceRequestService requestService;

    // GET /requests  — за REQUEST_VIEW_ALL (HEAD_OF_DEPT, SYSTEM_ADMIN)
    @GetMapping
    @PreAuthorize("hasAuthority('REQUEST_VIEW_ALL')")
    public ResponseEntity<Page<RequestSummaryDto>> listAll(
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable,
            @RequestParam(required = false) RequestStatus status) {
        return ResponseEntity.ok(requestService.listAll(status, pageable));
    }

    // GET /requests/mine — собствените заявки на потребителя
    @GetMapping("/mine")
    @PreAuthorize("hasAuthority('REQUEST_SUBMIT')")
    public ResponseEntity<Page<RequestSummaryDto>> listMine(
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(requestService.listMine(actor, pageable));
    }

    // GET /requests/{id}
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('REQUEST_SUBMIT', 'REQUEST_VIEW_ALL')")
    public ResponseEntity<RequestDetailDto> getById(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(requestService.getById(id, actor));
    }

    // POST /requests
    @PostMapping
    @PreAuthorize("hasAuthority('REQUEST_SUBMIT')")
    public ResponseEntity<RequestDetailDto> create(
            @Valid @RequestBody CreateRequestDto dto,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(requestService.create(dto, actor));
    }

    // POST /requests/{id}/actions  — одобрение / отказ / начало на преглед
    @PostMapping("/{id}/actions")
    @PreAuthorize("hasAuthority('REQUEST_APPROVE_DEPT')")
    public ResponseEntity<RequestDetailDto> applyAction(
            @PathVariable UUID id,
            @Valid @RequestBody ApprovalActionDto dto,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(requestService.applyAction(id, dto, actor));
    }

    // GET /requests/{id}/export/json
    @GetMapping("/{id}/export/json")
    @PreAuthorize("hasAnyAuthority('REQUEST_SUBMIT', 'REQUEST_VIEW_ALL')")
    public ResponseEntity<RequestExportDto> exportJson(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(requestService.exportAsJson(id, actor));
    }

    // GET /requests/{id}/export/csv
    @GetMapping(value = "/{id}/export/csv", produces = "text/csv")
    @PreAuthorize("hasAnyAuthority('REQUEST_SUBMIT', 'REQUEST_VIEW_ALL')")
    public ResponseEntity<String> exportCsv(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {
        String csv = requestService.exportAsCsv(id, actor);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"request-" + id + ".csv\"")
            .contentType(MediaType.parseMediaType("text/csv"))
            .body(csv);
    }
}
