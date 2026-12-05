package bg.assetmanager.domain.procurement;

import bg.assetmanager.domain.request.ResourceRequest;
import bg.assetmanager.domain.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "purchase_orders")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PurchaseOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resource_request_id")
    private ResourceRequest resourceRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selected_offer_id")
    private ProcurementOffer selectedOffer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private PurchaseOrderStatus status = PurchaseOrderStatus.DRAFT;

    @Column(name = "selection_rationale", columnDefinition = "TEXT")
    private String selectionRationale;

    @Column(name = "expected_delivery_date")
    private LocalDate expectedDeliveryDate;

    @Column(name = "total_price_excl_vat", precision = 12, scale = 2)
    private BigDecimal totalPriceExclVat;

    @Column(name = "budget_line")
    private String budgetLine;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "approval_history", columnDefinition = "jsonb")
    @Builder.Default
    private String approvalHistory = "[]";

    @Column(name = "report_pdf_url", length = 1000)
    private String reportPdfUrl;

    @Column(name = "order_reference", length = 100)
    private String orderReference;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
