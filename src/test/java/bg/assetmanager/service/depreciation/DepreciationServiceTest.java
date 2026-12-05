package bg.assetmanager.service.depreciation;

import bg.assetmanager.domain.server.PhysicalServer;
import bg.assetmanager.domain.server.ServerStatus;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.web.dto.depreciation.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DepreciationServiceTest {

    @Mock PhysicalServerRepository serverRepo;

    @InjectMocks DepreciationService service;

    // -------------------------------------------------------
    // getReport — single server
    // -------------------------------------------------------

    @Test
    void getReport_serverNotFound_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(serverRepo.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getReport(id))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("not found");
    }

    @Test
    void getReport_noFinancialData_returnsNullDepreciation() throws Exception {
        PhysicalServer s = serverWithNoFinancials("srv-no-fin");
        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));

        DepreciationDetailDto result = service.getReport(s.getId());

        assertThat(result.summary().annualDepreciation()).isNull();
        assertThat(result.summary().currentBookValue()).isNull();
        assertThat(result.schedule()).isEmpty();
    }

    @Test
    void getReport_fullyDepreciatedServer_bookValueIsZero() throws Exception {
        PhysicalServer s = server("srv-old",
            new BigDecimal("10000"), LocalDate.now().minusYears(6), 5, null);
        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));

        DepreciationDetailDto result = service.getReport(s.getId());

        assertThat(result.summary().currentBookValue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.summary().fullyDepreciated()).isTrue();
        assertThat(result.summary().percentDepreciated()).isEqualTo(100.0);
    }

    @Test
    void getReport_halfwayDepreciated_correctCalculations() throws Exception {
        // purchased 2.5 years ago, 5-year life → ~50% depreciated
        LocalDate purchaseDate = LocalDate.now().minusMonths(30);
        PhysicalServer s = server("srv-mid",
            new BigDecimal("12000"), purchaseDate, 5, null);
        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));

        DepreciationDetailDto result = service.getReport(s.getId());
        DepreciationReportDto summary = result.summary();

        assertThat(summary.annualDepreciation()).isEqualByComparingTo(new BigDecimal("2400.00"));
        assertThat(summary.monthlyDepreciation()).isEqualByComparingTo(new BigDecimal("200.00"));
        assertThat(summary.currentBookValue()).isPositive();
        assertThat(summary.currentBookValue()).isLessThan(new BigDecimal("12000"));
        assertThat(summary.fullyDepreciated()).isFalse();
        assertThat(summary.percentDepreciated()).isBetween(40.0, 60.0);
    }

    @Test
    void getReport_scheduleHasCorrectLength() throws Exception {
        PhysicalServer s = server("srv-sched",
            new BigDecimal("6000"), LocalDate.now().minusMonths(6), 5, null);
        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));

        DepreciationDetailDto result = service.getReport(s.getId());

        assertThat(result.schedule()).hasSize(60);  // 5 years * 12 months
    }

    @Test
    void getReport_scheduleLastEntryBookValueIsZero() throws Exception {
        PhysicalServer s = server("srv-plan",
            new BigDecimal("6000"), LocalDate.now().minusYears(1), 5, null);
        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));

        List<DepreciationScheduleEntryDto> schedule = service.getReport(s.getId()).schedule();

        DepreciationScheduleEntryDto last = schedule.get(schedule.size() - 1);
        assertThat(last.bookValueAtEnd()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getReport_tcoIncludesPowerCosts() throws Exception {
        // 24 months in service, 100/month power → totalPower = 2400
        LocalDate purchaseDate = LocalDate.now().minusMonths(24);
        PhysicalServer s = server("srv-tco",
            new BigDecimal("10000"), purchaseDate, 5, new BigDecimal("100"));
        when(serverRepo.findById(s.getId())).thenReturn(Optional.of(s));

        DepreciationReportDto summary = service.getReport(s.getId()).summary();

        assertThat(summary.totalPowerCostToDate()).isEqualByComparingTo(new BigDecimal("2400.00"));
        assertThat(summary.totalCostOfOwnershipToDate()).isEqualByComparingTo(new BigDecimal("12400.00"));
    }

    // -------------------------------------------------------
    // getFleetSummary
    // -------------------------------------------------------

    @Test
    void getFleetSummary_excludesDecommissionedServers() throws Exception {
        PhysicalServer active = server("srv-active",
            new BigDecimal("5000"), LocalDate.now().minusYears(1), 5, null);
        PhysicalServer decommissioned = server("srv-decom",
            new BigDecimal("3000"), LocalDate.now().minusYears(7), 5, null);
        setField(decommissioned, "status", ServerStatus.DECOMMISSIONED);

        when(serverRepo.findAll()).thenReturn(List.of(active, decommissioned));

        FleetDepreciationSummaryDto result = service.getFleetSummary();

        assertThat(result.totalServers()).isEqualTo(1);
        assertThat(result.servers()).hasSize(1);
        assertThat(result.servers().get(0).hostname()).isEqualTo("srv-active");
    }

    @Test
    void getFleetSummary_aggregatesCorrectly() throws Exception {
        PhysicalServer s1 = server("srv-1", new BigDecimal("10000"),
            LocalDate.now().minusYears(6), 5, new BigDecimal("50"));   // fully depreciated
        PhysicalServer s2 = server("srv-2", new BigDecimal("8000"),
            LocalDate.now().minusYears(2), 5, new BigDecimal("80"));   // in progress

        when(serverRepo.findAll()).thenReturn(List.of(s1, s2));

        FleetDepreciationSummaryDto result = service.getFleetSummary();

        assertThat(result.totalServers()).isEqualTo(2);
        assertThat(result.serversWithFinancialData()).isEqualTo(2);
        assertThat(result.fullyDepreciatedServers()).isEqualTo(1);
        assertThat(result.totalOriginalValue()).isEqualByComparingTo(new BigDecimal("18000.00"));
        assertThat(result.totalCurrentBookValue()).isNotNull().isLessThan(new BigDecimal("18000"));
    }

    @Test
    void getFleetSummary_serverWithNoFinancials_countedButNoDepreciation() throws Exception {
        PhysicalServer withData = server("srv-data",
            new BigDecimal("5000"), LocalDate.now().minusYears(1), 5, null);
        PhysicalServer noData = serverWithNoFinancials("srv-nodata");

        when(serverRepo.findAll()).thenReturn(List.of(withData, noData));

        FleetDepreciationSummaryDto result = service.getFleetSummary();

        assertThat(result.totalServers()).isEqualTo(2);
        assertThat(result.serversWithFinancialData()).isEqualTo(1);
    }

    // -------------------------------------------------------
    // Helpers
    // -------------------------------------------------------

    private PhysicalServer server(String hostname, BigDecimal price,
                                   LocalDate purchaseDate, int lifeYears,
                                   BigDecimal monthlyPower) throws Exception {
        PhysicalServer s = PhysicalServer.builder()
            .hostname(hostname)
            .status(ServerStatus.ACTIVE)
            .purchasePriceExclVat(price)
            .purchaseDate(purchaseDate)
            .usefulLifeYears(lifeYears)
            .monthlyPowerCost(monthlyPower)
            .build();
        setField(s, "id", UUID.randomUUID());
        return s;
    }

    private PhysicalServer serverWithNoFinancials(String hostname) throws Exception {
        PhysicalServer s = PhysicalServer.builder()
            .hostname(hostname)
            .status(ServerStatus.ACTIVE)
            .build();
        setField(s, "id", UUID.randomUUID());
        return s;
    }

    private void setField(Object obj, String fieldName, Object value) throws Exception {
        Field f = obj.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(obj, value);
    }
}
