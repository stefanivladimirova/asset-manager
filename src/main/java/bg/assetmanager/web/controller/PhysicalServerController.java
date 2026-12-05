package bg.assetmanager.web.controller;

import bg.assetmanager.domain.server.ServerDocument;
import bg.assetmanager.domain.server.ServerStatus;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.server.DocumentStorageService;
import bg.assetmanager.service.server.PhysicalServerService;
import bg.assetmanager.web.dto.server.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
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
@RequestMapping("/servers")
@RequiredArgsConstructor
public class PhysicalServerController {

    private final PhysicalServerService serverService;
    private final DocumentStorageService documentStorageService;

    // GET /servers?page=0&size=20&sort=hostname
    @GetMapping
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public ResponseEntity<Page<ServerSummaryResponse>> listAll(
            @PageableDefault(size = 20, sort = "hostname") Pageable pageable,
            @RequestParam(required = false) ServerStatus status) {

        Page<ServerSummaryResponse> result = status != null
            ? serverService.listByStatus(status, pageable)
            : serverService.listAll(pageable);

        return ResponseEntity.ok(result);
    }

    // GET /servers/{id}
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public ResponseEntity<ServerDetailResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(serverService.getById(id));
    }

    // POST /servers
    @PostMapping
    @PreAuthorize("hasAuthority('SERVER_CREATE')")
    public ResponseEntity<ServerDetailResponse> create(
            @Valid @RequestBody CreateServerRequest request,
            @AuthenticationPrincipal User actor) {

        ServerDetailResponse created = serverService.create(request, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    // PATCH /servers/{id}
    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('SERVER_EDIT')")
    public ResponseEntity<ServerDetailResponse> update(
            @PathVariable UUID id,
            @RequestBody UpdateServerRequest request,
            @AuthenticationPrincipal User actor) {

        return ResponseEntity.ok(serverService.update(id, request, actor));
    }

    // POST /servers/{id}/transitions
    @PostMapping("/{id}/transitions")
    @PreAuthorize("hasAuthority('SERVER_LIFECYCLE')")
    public ResponseEntity<ServerDetailResponse> applyTransition(
            @PathVariable UUID id,
            @Valid @RequestBody ServerTransitionRequest request,
            @AuthenticationPrincipal User actor,
            HttpServletRequest httpRequest) {

        return ResponseEntity.ok(
            serverService.applyTransition(id, request, actor, getClientIp(httpRequest))
        );
    }

    // GET /servers/{id}/transitions
    @GetMapping("/{id}/transitions")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public ResponseEntity<List<TransitionHistoryEntry>> getTransitionHistory(
            @PathVariable UUID id) {

        return ResponseEntity.ok(serverService.getTransitionHistory(id));
    }

    // ── Attachments (uploaded files) ───────────────────────────────────────────

    // GET /servers/{id}/attachments
    @GetMapping("/{id}/attachments")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public ResponseEntity<List<ServerDocumentResponse>> listDocuments(@PathVariable UUID id) {
        List<ServerDocumentResponse> docs = documentStorageService.listForServer(id).stream()
            .map(d -> new ServerDocumentResponse(
                d.getId(),
                d.getOriginalName(),
                d.getMimeType(),
                d.getSizeBytes(),
                d.getUploadedBy() != null ? d.getUploadedBy().getUsername() : null,
                d.getUploadedAt()
            ))
            .toList();
        return ResponseEntity.ok(docs);
    }

    // POST /servers/{id}/attachments  (multipart/form-data, field: file)
    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('SERVER_EDIT')")
    public ResponseEntity<ServerDocumentResponse> uploadDocument(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User actor) {

        ServerDocument doc = documentStorageService.store(id, file, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(new ServerDocumentResponse(
            doc.getId(),
            doc.getOriginalName(),
            doc.getMimeType(),
            doc.getSizeBytes(),
            doc.getUploadedBy() != null ? doc.getUploadedBy().getUsername() : null,
            doc.getUploadedAt()
        ));
    }

    // GET /servers/{id}/attachments/{docId}/download
    @GetMapping("/{id}/attachments/{docId}/download")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public ResponseEntity<Resource> downloadDocument(
            @PathVariable UUID id,
            @PathVariable Long docId) {

        Path filePath = documentStorageService.resolveFile(id, docId);
        Resource resource = new PathResource(filePath);

        String originalName = documentStorageService.listForServer(id).stream()
            .filter(d -> d.getId().equals(docId))
            .findFirst()
            .map(ServerDocument::getOriginalName)
            .orElse("document");

        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(originalName).build().toString())
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .body(resource);
    }

    // DELETE /servers/{id}/attachments/{docId}
    @DeleteMapping("/{id}/attachments/{docId}")
    @PreAuthorize("hasAuthority('SERVER_EDIT')")
    public ResponseEntity<Void> deleteDocument(
            @PathVariable UUID id,
            @PathVariable Long docId) {

        documentStorageService.delete(id, docId);
        return ResponseEntity.noContent().build();
    }

    // POST /servers/import
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('SERVER_CREATE')")
    public ResponseEntity<bg.assetmanager.web.dto.server.BulkImportResult> importServers(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(serverService.bulkImport(file, actor));
    }

    // GET /servers/{id}/picture
    @GetMapping("/{id}/picture")
    public ResponseEntity<org.springframework.core.io.Resource> getPicture(@PathVariable UUID id) {
        return serverService.servePicture(id);
    }

    // POST /servers/{id}/picture
    @PostMapping(value = "/{id}/picture", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('SERVER_EDIT')")
    public ResponseEntity<Void> uploadPicture(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User actor) {
        serverService.uploadPicture(id, file, actor);
        return ResponseEntity.noContent().build();
    }

    // DELETE /servers/{id}/picture
    @DeleteMapping("/{id}/picture")
    @PreAuthorize("hasAuthority('SERVER_EDIT')")
    public ResponseEntity<Void> deletePicture(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {
        serverService.deletePicture(id, actor);
        return ResponseEntity.noContent().build();
    }

    private String getClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
