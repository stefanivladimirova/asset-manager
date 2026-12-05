package bg.assetmanager.web.dto.request;

public record RequestExportDto(
    String json,
    String exportChecksum,   // SHA-256 на текущия JSON export
    String originalChecksum  // SHA-256 изчислен при подаване на заявката
) {}
