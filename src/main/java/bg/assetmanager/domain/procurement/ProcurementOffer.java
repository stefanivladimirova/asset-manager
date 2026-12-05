package bg.assetmanager.domain.procurement;

import bg.assetmanager.domain.request.ResourceRequest;
import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "procurement_offers")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProcurementOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resource_request_id")
    private ResourceRequest resourceRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "product_name", nullable = false, length = 500)
    private String productName;

    private String manufacturer;
    private String model;

    @Column(columnDefinition = "TEXT")
    private String specs;

    @Column(name = "unit_price_excl_vat", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPriceExclVat;

    @Column(name = "vat_rate", nullable = false, precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal vatRate = new BigDecimal("20.00");

    // Стъпкова доставка — МП изискване
    @Column(name = "delivery_phase", nullable = false)
    @Builder.Default
    private Integer deliveryPhase = 1;

    @Column(name = "phase_description", length = 500)
    private String phaseDescription;

    @Column(name = "offer_valid_until")
    private LocalDate offerValidUntil;

    @Column(name = "offer_pdf_url", length = 1000)
    private String offerPdfUrl;

    @Column(name = "product_url", length = 1000)
    private String productUrl;

    @Column(name = "is_preferred", nullable = false)
    @Builder.Default
    private boolean preferred = false;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    public BigDecimal totalPriceInclVat() {
        return unitPriceExclVat.multiply(BigDecimal.ONE.add(vatRate.divide(new java.math.BigDecimal("100"))));
    }
}
