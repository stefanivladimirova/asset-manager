package bg.assetmanager.web.controller;

import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.decommission.DecommissionService;
import bg.assetmanager.web.dto.decommission.DecommissionRecordDto;
import bg.assetmanager.web.dto.decommission.DecommissionRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class DecommissionController {

    private final DecommissionService decommissionService;

    /**
     * Бракуване на сървър.
     * POST /servers/{id}/decommission
     * Изисква SERVER_DECOMMISSION + валиден TOTP код.
     */
    @PostMapping("/servers/{id}/decommission")
    @ResponseStatus(HttpStatus.OK)
    public DecommissionRecordDto decommission(
            @PathVariable UUID id,
            @Valid @RequestBody DecommissionRequest req,
            @AuthenticationPrincipal User actor) {
        return decommissionService.decommission(id, req, actor);
    }

    /**
     * История на бракуванията за даден сървър.
     * GET /servers/{id}/decommission/history
     */
    @GetMapping("/servers/{id}/decommission/history")
    public List<DecommissionRecordDto> history(@PathVariable UUID id) {
        return decommissionService.getHistory(id);
    }
}
