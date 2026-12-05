package bg.assetmanager.web.dto.server;

import bg.assetmanager.domain.server.ServerHardwareHistory;

import java.math.BigDecimal;
import java.time.Instant;

public record HardwareHistoryDto(
    Long id,
    String changeType,
    String component,
    String oldValue,
    String newValue,
    BigDecimal cost,
    String performedBy,
    Instant performedAt,
    String notes
) {
    public static HardwareHistoryDto from(ServerHardwareHistory h) {
        return new HardwareHistoryDto(
            h.getId(),
            h.getChangeType(),
            h.getComponent(),
            h.getOldValue(),
            h.getNewValue(),
            h.getCost(),
            h.getPerformedBy() != null ? h.getPerformedBy().getUsername() : null,
            h.getPerformedAt(),
            h.getNotes()
        );
    }
}
