package bg.assetmanager.domain.server;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import bg.assetmanager.domain.user.User;

@Entity
@Table(name = "physical_servers")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PhysicalServer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // Идентификация
    @Column(nullable = false, unique = true)
    private String hostname;

    @Column(name = "inventory_number", unique = true)
    private String inventoryNumber;

    @Column(name = "accounting_number")
    private String accountingNumber;

    @Column(name = "serial_number")
    private String serialNumber;

    // State Machine статус
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private ServerStatus status = ServerStatus.REQUESTED;

    // Технически характеристики
    private String manufacturer;
    private String model;

    @Column(name = "cpu_specs", length = 500)
    private String cpuSpecs;

    @Column(name = "ram_gb")
    private Integer ramGb;

    @Column(name = "disk_specs", length = 500)
    private String diskSpecs;

    @Column(name = "cpu_cores")
    private Integer cpuCores;

    @Column(name = "total_disk_gb")
    private Integer totalDiskGb;

    @Column(name = "gpu_specs", length = 500)
    private String gpuSpecs;

    @Column(name = "psu_specs")
    private String psuSpecs;

    @Column(name = "os_hypervisor")
    private String osHypervisor;

    // Местоположение
    @Column(name = "location_address", length = 500)
    private String locationAddress;

    @Column(name = "location_building")
    private String locationBuilding;

    @Column(name = "location_room")
    private String locationRoom;

    @Column(name = "rack_name")
    private String rackName;

    @Column(name = "rack_unit")
    private String rackUnit;

    // Мрежа
    @Column(name = "internal_ip", length = 45)
    private String internalIp;

    @Column(name = "public_ip", length = 45)
    private String publicIp;

    @Column(name = "ipmi_ip", length = 45)
    private String ipmiIp;

    // Финанси
    @Column(name = "purchase_date")
    private LocalDate purchaseDate;

    @Column(name = "warranty_expiry_date")
    private LocalDate warrantyExpiryDate;

    @Column(name = "purchase_price_excl_vat", precision = 12, scale = 2)
    private BigDecimal purchasePriceExclVat;

    @Column(name = "useful_life_years")
    @Builder.Default
    private Integer usefulLifeYears = 5;

    @Column(name = "monthly_power_cost", precision = 8, scale = 2)
    private BigDecimal monthlyPowerCost;

    @Column(name = "supplier_name")
    private String supplierName;

    // Документи (URL-ове)
    @Column(name = "invoice_url", length = 1000)
    private String invoiceUrl;

    @Column(name = "warranty_card_url", length = 1000)
    private String warrantyCardUrl;

    @Column(name = "remote_console_url", length = 1000)
    private String remoteConsoleUrl;

    @Column(name = "monitoring_url", length = 1000)
    private String monitoringUrl;

    @Column(name = "datasheet_url", length = 1000)
    private String datasheetUrl;

    @Column(name = "picture_url", length = 500)
    private String pictureUrl;

    // Отговорно лице
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
