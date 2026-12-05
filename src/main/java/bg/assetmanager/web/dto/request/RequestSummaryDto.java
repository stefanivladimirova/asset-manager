package bg.assetmanager.web.dto.request;

import bg.assetmanager.domain.request.RequestPriority;
import bg.assetmanager.domain.request.RequestStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record RequestSummaryDto(
    UUID id,
    String requesterUsername,
    String requesterFullName,
    String department,
    String purpose,
    Integer requiredCpu,
    Integer requiredRamGb,
    Integer requiredDiskGb,
    Integer expectedUsers,
    RequestPriority priority,
    String justification,
    RequestStatus status,
    LocalDate periodStart,
    LocalDate periodEnd,
    Instant createdAt
) {}
