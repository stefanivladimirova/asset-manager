package bg.assetmanager.web.dto.server;

import java.util.List;

public record BulkImportResult(
    int created,
    int skipped,
    List<RowError> errors
) {
    public record RowError(int row, String message) {}
}
