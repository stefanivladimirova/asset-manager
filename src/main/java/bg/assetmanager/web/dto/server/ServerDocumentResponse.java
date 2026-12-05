package bg.assetmanager.web.dto.server;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ServerDocumentResponse(
    Long id,
    String originalName,
    String mimeType,
    Long sizeBytes,
    String uploadedBy,
    Instant uploadedAt
) {}
