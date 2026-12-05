package bg.assetmanager.web.dto.procurement;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public record SupplierDto(
    Long id,
    @NotBlank String name,
    String contactName,
    String email,
    String phone,
    String address,
    String website,
    String notes,
    boolean active,
    Instant createdAt
) {}
