package bg.assetmanager.web.dto.request;

import bg.assetmanager.domain.request.RequestPriority;
import bg.assetmanager.domain.request.RequestStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RequestDetailDto(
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
    LocalDate periodStart,
    LocalDate periodEnd,
    RequestStatus status,
    String contentHash,
    Object approvalHistory,
    Instant createdAt,
    Instant updatedAt
) {}
