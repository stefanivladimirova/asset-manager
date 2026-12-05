package bg.assetmanager.web.dto.procurement;

import jakarta.validation.constraints.NotBlank;

public record CreateSupplierRequest(
    @NotBlank String name,
    String contactName,
    String email,
    String phone,
    String address,
    String website,
    String notes
) {}
