package bg.assetmanager.web.controller;

import bg.assetmanager.service.depreciation.DepreciationService;
import bg.assetmanager.web.dto.depreciation.DepreciationDetailDto;
import bg.assetmanager.web.dto.depreciation.FleetDepreciationSummaryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class DepreciationController {

    private final DepreciationService depreciationService;

    /**
     * Детайлен амортизационен отчет + месечен план за един сървър.
     * GET /servers/{id}/depreciation
     */
    @GetMapping("/servers/{id}/depreciation")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public DepreciationDetailDto getServerDepreciation(@PathVariable UUID id) {
        return depreciationService.getReport(id);
    }

    /**
     * Агрегиран флотов амортизационен отчет.
     * GET /servers/depreciation/summary
     */
    @GetMapping("/servers/depreciation/summary")
    @PreAuthorize("hasAuthority('SERVER_VIEW')")
    public FleetDepreciationSummaryDto getFleetSummary() {
        return depreciationService.getFleetSummary();
    }
}
