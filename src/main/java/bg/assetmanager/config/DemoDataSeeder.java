package bg.assetmanager.config;

import bg.assetmanager.domain.server.*;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import bg.assetmanager.repository.server.VirtualMachineRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Seeds realistic demo data on first startup:
 *  - 3 production servers (ACTIVE) with hardware specs
 *  - 3-6 VMs per server
 *  - 7 days of metric snapshots every 30 minutes
 *
 * Load profile:
 *  - Weekday 08:00–18:00 (EET): high load
 *  - Weekday night / weekends: low load
 *  - Each VM has its own baseline so the fleet looks varied
 *
 * Skipped if ACTIVE servers already exist.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    private final PhysicalServerRepository serverRepo;
    private final VirtualMachineRepository vmRepo;
    private final JdbcTemplate jdbc;

    @PersistenceContext
    private EntityManager em;

    private static final ZoneId EET = ZoneId.of("Europe/Sofia");

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        long activeCount = serverRepo.findAll().stream()
            .filter(s -> s.getStatus() == ServerStatus.ACTIVE)
            .count();
        if (activeCount > 0) {
            log.info("Demo data already present ({} ACTIVE servers) — skipping seeder", activeCount);
            return;
        }

        log.info("Seeding demo monitoring data...");

        List<PhysicalServer> servers = createServers();
        List<VirtualMachine> vms    = createVms(servers);

        // Flush JPA session so VMs are visible to JDBC before we INSERT metrics
        em.flush();

        seedMetricsHistory(vms);

        log.info("Demo seeder complete: {} servers, {} VMs, metrics for last 7 days",
            servers.size(), vms.size());
    }

    // -------------------------------------------------------
    // Servers
    // -------------------------------------------------------

    private List<PhysicalServer> createServers() {
        record ServerSpec(String hostname, String manufacturer, String model, String cpu,
                          int ramGb, String disk, String internalIp, String locationBuilding,
                          String locationRoom, String rackName) {}

        List<ServerSpec> specs = List.of(
            new ServerSpec("prod-srv-01", "Dell", "PowerEdge R750",
                "2× Intel Xeon Gold 6338 (64 cores)", 512,
                "8× 3.84 TB SSD NVMe",
                "10.0.1.10", "Main Campus – Block A", "Server Room 101", "RACK-A1"),
            new ServerSpec("prod-srv-02", "HPE", "ProLiant DL380 Gen10",
                "2× AMD EPYC 7763 (128 cores)", 256,
                "4× 1.92 TB SSD NVMe",
                "10.0.1.11", "Main Campus – Block A", "Server Room 101", "RACK-A2"),
            new ServerSpec("prod-srv-03", "Lenovo", "ThinkSystem SR650 V3",
                "2× Intel Xeon Silver 4316 (40 cores)", 384,
                "6× 960 GB SSD SATA",
                "10.0.1.12", "Main Campus – Block B", "Server Room 201", "RACK-B1")
        );

        List<PhysicalServer> saved = new ArrayList<>();
        for (ServerSpec s : specs) {
            if (serverRepo.existsByHostname(s.hostname())) continue;
            PhysicalServer server = PhysicalServer.builder()
                .hostname(s.hostname())
                .status(ServerStatus.ACTIVE)
                .manufacturer(s.manufacturer())
                .model(s.model())
                .cpuSpecs(s.cpu())
                .ramGb(s.ramGb())
                .diskSpecs(s.disk())
                .internalIp(s.internalIp())
                .locationBuilding(s.locationBuilding())
                .locationRoom(s.locationRoom())
                .rackName(s.rackName())
                .osHypervisor("VMware ESXi 8.0")
                .purchaseDate(LocalDate.of(2023, 3, 15))
                .warrantyExpiryDate(LocalDate.of(2028, 3, 15))
                .purchasePriceExclVat(new BigDecimal("48000.00"))
                .usefulLifeYears(5)
                .monthlyPowerCost(new BigDecimal("145.00"))
                .supplierName("TechSupply Ltd.")
                .inventoryNumber("INV-" + s.hostname().toUpperCase())
                .notes("Production server – demo data")
                .build();
            saved.add(serverRepo.save(server));
        }
        return saved;
    }

    // -------------------------------------------------------
    // VMs
    // -------------------------------------------------------

    private List<VirtualMachine> createVms(List<PhysicalServer> servers) {
        record VmSpec(String name, String project, BigDecimal vcpu, BigDecimal ram, BigDecimal disk, String os) {}

        Map<String, List<VmSpec>> vmMap = Map.of(
            "prod-srv-01", List.of(
                new VmSpec("web-frontend-01",  "WebApp",      bd(4),  bd(16), bd(200), "Ubuntu 22.04"),
                new VmSpec("web-frontend-02",  "WebApp",      bd(4),  bd(16), bd(200), "Ubuntu 22.04"),
                new VmSpec("api-gateway-01",   "WebApp",      bd(8),  bd(32), bd(100), "Ubuntu 22.04"),
                new VmSpec("db-primary-01",    "Database",    bd(16), bd(64), bd(2000),"Ubuntu 22.04"),
                new VmSpec("db-replica-01",    "Database",    bd(8),  bd(32), bd(2000),"Ubuntu 22.04"),
                new VmSpec("cache-redis-01",   "Caching",     bd(2),  bd(8),  bd(50),  "Ubuntu 22.04")
            ),
            "prod-srv-02", List.of(
                new VmSpec("ml-training-01",   "ML Platform", bd(32), bd(128),bd(500), "Ubuntu 22.04"),
                new VmSpec("ml-inference-01",  "ML Platform", bd(16), bd(64), bd(200), "Ubuntu 22.04"),
                new VmSpec("analytics-01",     "Analytics",   bd(8),  bd(32), bd(300), "Ubuntu 22.04"),
                new VmSpec("analytics-02",     "Analytics",   bd(8),  bd(32), bd(300), "Ubuntu 22.04")
            ),
            "prod-srv-03", List.of(
                new VmSpec("ci-runner-01",     "DevOps",      bd(4),  bd(16), bd(100), "Ubuntu 22.04"),
                new VmSpec("ci-runner-02",     "DevOps",      bd(4),  bd(16), bd(100), "Ubuntu 22.04"),
                new VmSpec("monitoring-stack", "Ops",         bd(4),  bd(16), bd(200), "Ubuntu 22.04"),
                new VmSpec("log-aggregator",   "Ops",         bd(2),  bd(8),  bd(1000),"Ubuntu 22.04")
            )
        );

        List<VirtualMachine> all = new ArrayList<>();
        for (PhysicalServer server : servers) {
            List<VmSpec> specs = vmMap.getOrDefault(server.getHostname(), List.of());
            for (VmSpec spec : specs) {
                VirtualMachine vm = VirtualMachine.builder()
                    .physicalServer(server)
                    .name(spec.name())
                    .type(VmType.VM)
                    .status(VmStatus.ACTIVE)
                    .vcpuCount(spec.vcpu())
                    .ramGb(spec.ram())
                    .diskGb(spec.disk())
                    .assignedProject(spec.project())
                    .osImage(spec.os())
                    .periodStart(LocalDate.of(2024, 1, 1))
                    .build();
                all.add(vmRepo.save(vm));
            }
        }
        return all;
    }

    // -------------------------------------------------------
    // Metrics history — 7 days, every 30 minutes
    // -------------------------------------------------------

    private void seedMetricsHistory(List<VirtualMachine> vms) {
        Random rnd = new Random(42); // fixed seed for reproducibility

        // Each VM gets its own personality: (cpuBase, ramBase, diskBase)
        // These are the "idle" baselines; peak hours multiply by peakFactor
        record VmProfile(double cpuBase, double ramBase, double diskBase, double peakFactor) {}
        Map<UUID, VmProfile> profiles = new HashMap<>();
        for (VirtualMachine vm : vms) {
            profiles.put(vm.getId(), new VmProfile(
                10 + rnd.nextDouble() * 20,   // cpu base 10–30%
                25 + rnd.nextDouble() * 25,   // ram base 25–50%
                15 + rnd.nextDouble() * 20,   // disk base 15–35%
                1.8 + rnd.nextDouble() * 1.2  // peak factor 1.8×–3.0×
            ));
        }

        Instant sevenDaysAgo = Instant.now().minus(7, ChronoUnit.DAYS)
            .truncatedTo(ChronoUnit.HOURS);

        List<Object[]> batch = new ArrayList<>();

        Instant cursor = sevenDaysAgo;
        Instant now    = Instant.now();

        while (cursor.isBefore(now)) {
            ZonedDateTime zdt    = cursor.atZone(EET);
            int           hour   = zdt.getHour();
            DayOfWeek     dow    = zdt.getDayOfWeek();

            boolean isBusinessHour = (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY)
                && hour >= 8 && hour < 18;
            boolean isMorningRamp  = (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY)
                && (hour == 7 || hour == 18);  // ramp up/down edges

            double loadMultiplier = isBusinessHour ? 1.0
                : isMorningRamp   ? 0.6
                : (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) ? 0.25
                : 0.35;  // weekday night

            for (VirtualMachine vm : vms) {
                VmProfile p = profiles.get(vm.getId());

                double effectivePeak = isBusinessHour ? p.peakFactor() : 1.0;
                double jitter        = 0.85 + rnd.nextDouble() * 0.3; // ±15% noise

                double cpu  = clamp(p.cpuBase() * effectivePeak * loadMultiplier * jitter);
                double ram  = clamp(p.ramBase()  * (1 + (effectivePeak - 1) * 0.4 * loadMultiplier) * jitter);
                double disk = clamp(p.diskBase() + (isBusinessHour ? rnd.nextDouble() * 5 : 0));

                double netRx = isBusinessHour
                    ? 2  + rnd.nextDouble() * 48
                    : 0.1 + rnd.nextDouble() * 5;
                double netTx = isBusinessHour
                    ? 0.5 + rnd.nextDouble() * 20
                    : 0.05 + rnd.nextDouble() * 2;

                batch.add(new Object[]{
                    vm.getId().toString(),
                    round2(cpu), round2(ram), round2(disk),
                    round2(netRx), round2(netTx),
                    java.sql.Timestamp.from(cursor)
                });
            }

            // Flush every 500 rows
            if (batch.size() >= 500) {
                flushBatch(batch);
                batch.clear();
            }

            cursor = cursor.plus(30, ChronoUnit.MINUTES);
        }

        if (!batch.isEmpty()) flushBatch(batch);
    }

    private void flushBatch(List<Object[]> batch) {
        jdbc.batchUpdate(
            "INSERT INTO vm_metrics_snapshots " +
            "(vm_id, cpu_usage_pct, ram_usage_pct, disk_usage_pct, network_rx_mb, network_tx_mb, recorded_at) " +
            "VALUES (?::uuid, ?, ?, ?, ?, ?, ?)",
            batch
        );
    }

    // -------------------------------------------------------
    // Utilities
    // -------------------------------------------------------

    private double clamp(double v) { return Math.max(1.0, Math.min(99.0, v)); }
    private double round2(double v) { return Math.round(v * 100.0) / 100.0; }
    private static BigDecimal bd(int v) { return BigDecimal.valueOf(v); }
}
