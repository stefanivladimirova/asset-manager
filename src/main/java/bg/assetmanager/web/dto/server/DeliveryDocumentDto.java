package bg.assetmanager.web.dto.server;

import bg.assetmanager.domain.server.DeliveryDocument;

import java.time.Instant;

public record DeliveryDocumentDto(
    Long id,
    String docType,
    String fileUrl,
    String description,
    String uploadedBy,
    Instant uploadedAt
) {
    public static DeliveryDocumentDto from(DeliveryDocument d) {
        return new DeliveryDocumentDto(
            d.getId(),
            d.getDocType(),
            d.getFileUrl(),
            d.getDescription(),
            d.getUploadedBy() != null ? d.getUploadedBy().getUsername() : null,
            d.getUploadedAt()
        );
    }
}
