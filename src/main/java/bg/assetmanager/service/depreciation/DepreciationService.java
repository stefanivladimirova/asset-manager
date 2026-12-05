package bg.assetmanager.service.depreciation;

import bg.assetmanager.domain.server.PhysicalServer;
import bg.assetmanager.domain.server.ServerStatus;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.service.repair.RepairCostService;
import bg.assetmanager.web.dto.depreciation.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * М10 — Динамично изчисляване на амортизация (линеен модел).
 *
 * МП изискване: балансовата стойност НЕ се съхранява в БД —
 * изчислява се при всяка заявка спрямо текущата дата.
 */
@Service
@RequiredArgsConstructor
public class DepreciationService {

    private final PhysicalServerRepository serverRepo;
    private final RepairCostService repairCostService;

    // -------------------------------------------------------
    // Single-server report
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public DepreciationDetailDto getReport(UUID serverId) {
        PhysicalServer server = serverRepo.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Server not found: " + serverId));

        DepreciationReportDto summary = buildSummary(server);
        List<DepreciationScheduleEntryDto> schedule = buildSchedule(server);
        return new DepreciationDetailDto(summary, schedule);
    }

    // -------------------------------------------------------
    // Fleet summary (excludes DECOMMISSIONED)
    // -------------------------------------------------------

    @Transactional(readOnly = true)
    public FleetDepreciationSummaryDto getFleetSummary() {
        List<PhysicalServer> servers = serverRepo.findAll().stream()
            .filter(s -> s.getStatus() != ServerStatus.DECOMMISSIONED)
            .toList();

        List<DepreciationReportDto> reports = servers.stream()
            .map(this::buildSummary)
            .toList();

        int withData = (int) reports.stream()
            .filter(r -> r.purchasePriceExclVat() != null)
            .count();
        int fullyDep = (int) reports.stream()
            .filter(DepreciationReportDto::fullyDepreciated)
            .count();

        BigDecimal totalOriginal = sumNullable(reports.stream()
            .map(DepreciationReportDto::purchasePriceExclVat).toList());
        BigDecimal totalBook = sumNullable(reports.stream()
            .map(DepreciationReportDto::currentBookValue).toList());
        BigDecimal totalAccum = sumNullable(reports.stream()
            .map(DepreciationReportDto::accumulatedDepreciation).toList());
        BigDecimal totalAnnual = sumNullable(reports.stream()
            .map(DepreciationReportDto::annualDepreciation).toList());
        BigDecimal totalPower = sumNullable(reports.stream()
            .map(DepreciationReportDto::monthlyPowerCost).toList());
        BigDecimal totalTco = sumNullable(reports.stream()
            .map(DepreciationReportDto::totalCostOfOwnershipToDate).toList());

        return new FleetDepreciationSummaryDto(
            servers.size(), withData, fullyDep,
            totalOriginal, totalBook, totalAccum, totalAnnual,
            totalPower, totalTco, reports
        );
    }

    // -------------------------------------------------------
    // Core calculations
    // -------------------------------------------------------

    DepreciationReportDto buildSummary(PhysicalServer s) {
        LocalDate today = LocalDate.now();

        if (s.getPurchasePriceExclVat() == null
                || s.getPurchaseDate() == null
                || s.getUsefulLifeYears() == null
                || s.getUsefulLifeYears() <= 0) {
            return noFinancialData(s);
        }

        BigDecimal price = s.getPurchasePriceExclVat();
        int lifeYears = s.getUsefulLifeYears();
        LocalDate purchaseDate = s.getPurchaseDate();
        LocalDate fullyDepOn = purchaseDate.plusYears(lifeYears);

        BigDecimal annualDep = price.divide(BigDecimal.valueOf(lifeYears), 2, RoundingMode.HALF_UP);
        BigDecimal monthlyDep = price.divide(BigDecimal.valueOf((long) lifeYears * 12), 2, RoundingMode.HALF_UP);

        long daysInService = ChronoUnit.DAYS.between(purchaseDate, today);
        BigDecimal yearsElapsed = BigDecimal.valueOf(daysInService)
            .divide(BigDecimal.valueOf(365), 6, RoundingMode.HALF_UP);

        BigDecimal accumulated = annualDep.multiply(yearsElapsed)
            .min(price)
            .setScale(2, RoundingMode.HALF_UP);
        BigDecimal bookValue = price.subtract(accumulated).max(BigDecimal.ZERO);

        boolean fullyDepreciated = !today.isBefore(fullyDepOn);
        double pctDep = price.compareTo(BigDecimal.ZERO) == 0 ? 100.0
            : accumulated.divide(price, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).doubleValue();

        // TCO
        BigDecimal monthlyPower = s.getMonthlyPowerCost() != null
            ? s.getMonthlyPowerCost() : BigDecimal.ZERO;
        long monthsInService = ChronoUnit.MONTHS.between(purchaseDate, today);
        BigDecimal totalPower = monthlyPower.multiply(BigDecimal.valueOf(monthsInService))
            .setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalRepairs = repairCostService.totalForServer(s.getId());
        BigDecimal tco = price.add(totalPower).add(totalRepairs).setScale(2, RoundingMode.HALF_UP);

        return new DepreciationReportDto(
            s.getId(), s.getHostname(), s.getInventoryNumber(), s.getAccountingNumber(),
            purchaseDate, price, lifeYears,
            annualDep, monthlyDep, accumulated, bookValue,
            fullyDepreciated, fullyDepOn, daysInService,
            Math.min(pctDep, 100.0),
            s.getMonthlyPowerCost(), totalPower, totalRepairs, tco
        );
    }

    /**
     * Генерира пълен месечен амортизационен план от датата на покупка
     * до края на полезния живот.
     */
    List<DepreciationScheduleEntryDto> buildSchedule(PhysicalServer s) {
        if (s.getPurchasePriceExclVat() == null
                || s.getPurchaseDate() == null
                || s.getUsefulLifeYears() == null
                || s.getUsefulLifeYears() <= 0) {
            return List.of();
        }

        BigDecimal price = s.getPurchasePriceExclVat();
        int totalMonths = s.getUsefulLifeYears() * 12;
        BigDecimal monthlyDep = price.divide(BigDecimal.valueOf(totalMonths), 2, RoundingMode.HALF_UP);

        List<DepreciationScheduleEntryDto> schedule = new ArrayList<>(totalMonths);
        BigDecimal accumulated = BigDecimal.ZERO;
        LocalDate cursor = s.getPurchaseDate().withDayOfMonth(1);

        for (int i = 0; i < totalMonths; i++) {
            BigDecimal dep = (i == totalMonths - 1)
                ? price.subtract(accumulated).max(BigDecimal.ZERO)   // last month absorbs rounding
                : monthlyDep;

            accumulated = accumulated.add(dep).setScale(2, RoundingMode.HALF_UP);
            BigDecimal bookValue = price.subtract(accumulated).max(BigDecimal.ZERO);

            schedule.add(new DepreciationScheduleEntryDto(
                cursor.getYear(), cursor.getMonthValue(), cursor,
                dep, accumulated, bookValue
            ));
            cursor = cursor.plusMonths(1);
        }
        return schedule;
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private DepreciationReportDto noFinancialData(PhysicalServer s) {
        return new DepreciationReportDto(
            s.getId(), s.getHostname(), s.getInventoryNumber(), s.getAccountingNumber(),
            s.getPurchaseDate(), null, s.getUsefulLifeYears(),
            null, null, null, null,
            false, null, 0, 0.0,
            s.getMonthlyPowerCost(), null, BigDecimal.ZERO, null
        );
    }

    private BigDecimal sumNullable(List<BigDecimal> values) {
        return values.stream()
            .filter(v -> v != null)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);
    }
}
