package bg.assetmanager.service.procurement;

import bg.assetmanager.domain.procurement.*;
import bg.assetmanager.domain.user.*;
import bg.assetmanager.repository.procurement.*;
import bg.assetmanager.repository.request.ResourceRequestRepository;
import bg.assetmanager.service.procurement.PurchaseOrderPdfGenerator;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.service.security.MfaService;
import bg.assetmanager.web.dto.procurement.*;
import bg.assetmanager.web.dto.procurement.PurchaseApprovalRequest.PurchaseApprovalAction;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProcurementService")
class ProcurementServiceTest {

    @Mock SupplierRepository supplierRepository;
    @Mock ProcurementOfferRepository offerRepository;
    @Mock PurchaseOrderRepository orderRepository;
    @Mock ResourceRequestRepository requestRepository;
    @Mock PurchaseOrderPdfGenerator pdfGenerator;
    @Mock AuditService auditService;
    @Mock MfaService mfaService;
    @Spy  ObjectMapper objectMapper;

    @InjectMocks ProcurementService service;

    private User procSpec;
    private User headOfDept;
    private User financeManager;
    private Supplier supplier;
    private ProcurementOffer offer;
    private PurchaseOrder draftOrder;

    @BeforeEach
    void setUp() {
        procSpec = userWithPermissions("proc_spec", "ORDER_CREATE", "ORDER_VIEW", "OFFER_MANAGE",
            "SUPPLIER_MANAGE", "ORDER_APPROVE_DEPT");
        headOfDept = userWithPermissions("head_dept", "ORDER_APPROVE_DEPT");
        financeManager = userWithPermissions("finance_mgr", "PROCUREMENT_APPROVE");

        supplier = Supplier.builder().id(1L).name("Dell BG").active(true).build();

        offer = ProcurementOffer.builder()
            .id(10L)
            .supplier(supplier)
            .productName("Dell PowerEdge R740")
            .unitPriceExclVat(new BigDecimal("12000.00"))
            .vatRate(new BigDecimal("20.00"))
            .deliveryPhase(1)
            .build();

        draftOrder = PurchaseOrder.builder()
            .id(UUID.randomUUID())
            .selectedOffer(offer)
            .status(PurchaseOrderStatus.DRAFT)
            .totalPriceExclVat(new BigDecimal("12000.00"))
            .approvalHistory("[]")
            .build();
    }

    // -------------------------------------------------------
    // Multi-level approval workflow
    // -------------------------------------------------------

    @Nested
    @DisplayName("Multi-level approval workflow")
    class ApprovalWorkflowTests {

        @Test
        @DisplayName("DRAFT → PENDING_DEPT_APPROVAL чрез SUBMIT_FOR_DEPT")
        void submitForDept_movesPending() {
            when(orderRepository.findById(draftOrder.getId())).thenReturn(Optional.of(draftOrder));
            when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            PurchaseOrderDto result = service.applyApproval(draftOrder.getId(),
                new PurchaseApprovalRequest(PurchaseApprovalAction.SUBMIT_FOR_DEPT, null, null),
                procSpec);

            assertThat(result.status()).isEqualTo(PurchaseOrderStatus.PENDING_DEPT_APPROVAL);
        }

        @Test
        @DisplayName("PENDING_DEPT → DEPT_APPROVED чрез DEPT_APPROVE")
        void deptApprove_movesDeptApproved() {
            draftOrder.setStatus(PurchaseOrderStatus.PENDING_DEPT_APPROVAL);
            when(orderRepository.findById(draftOrder.getId())).thenReturn(Optional.of(draftOrder));
            when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            PurchaseOrderDto result = service.applyApproval(draftOrder.getId(),
                new PurchaseApprovalRequest(PurchaseApprovalAction.DEPT_APPROVE, "Одобрено", null),
                headOfDept);

            assertThat(result.status()).isEqualTo(PurchaseOrderStatus.DEPT_APPROVED);
        }

        @Test
        @DisplayName("DEPT_APPROVED → PENDING_FINANCE чрез SUBMIT_FOR_FINANCE")
        void submitForFinance_movesPendingFinance() {
            draftOrder.setStatus(PurchaseOrderStatus.DEPT_APPROVED);
            when(orderRepository.findById(draftOrder.getId())).thenReturn(Optional.of(draftOrder));
            when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            PurchaseOrderDto result = service.applyApproval(draftOrder.getId(),
                new PurchaseApprovalRequest(PurchaseApprovalAction.SUBMIT_FOR_FINANCE, null, null),
                procSpec);

            assertThat(result.status()).isEqualTo(PurchaseOrderStatus.PENDING_FINANCE_APPROVAL);
        }

        @Test
        @DisplayName("PENDING_FINANCE → FINANCE_APPROVED с валиден TOTP")
        void financeApprove_withValidTotp_movesFinanceApproved() {
            draftOrder.setStatus(PurchaseOrderStatus.PENDING_FINANCE_APPROVAL);
            when(orderRepository.findById(draftOrder.getId())).thenReturn(Optional.of(draftOrder));
            when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            doNothing().when(mfaService).verifyTotpOrThrow(any(), eq("123456"));

            PurchaseOrderDto result = service.applyApproval(draftOrder.getId(),
                new PurchaseApprovalRequest(PurchaseApprovalAction.FINANCE_APPROVE, "Финансово одобрено", "123456"),
                financeManager);

            assertThat(result.status()).isEqualTo(PurchaseOrderStatus.FINANCE_APPROVED);
            verify(mfaService).verifyTotpOrThrow(financeManager.getId(), "123456");
        }

        @Test
        @DisplayName("FINANCE_APPROVE без TOTP код → BAD_REQUEST")
        void financeApprove_withoutTotp_throwsBadRequest() {
            draftOrder.setStatus(PurchaseOrderStatus.PENDING_FINANCE_APPROVAL);

            assertThatThrownBy(() ->
                service.applyApproval(draftOrder.getId(),
                    new PurchaseApprovalRequest(PurchaseApprovalAction.FINANCE_APPROVE, null, null),
                    financeManager)
            ).isInstanceOf(ResponseStatusException.class)
             .hasMessageContaining("TOTP");
        }

        @Test
        @DisplayName("Отказ от HEAD_OF_DEPT → REJECTED")
        void deptReject_movesRejected() {
            draftOrder.setStatus(PurchaseOrderStatus.PENDING_DEPT_APPROVAL);
            when(orderRepository.findById(draftOrder.getId())).thenReturn(Optional.of(draftOrder));
            when(orderRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            PurchaseOrderDto result = service.applyApproval(draftOrder.getId(),
                new PurchaseApprovalRequest(PurchaseApprovalAction.DEPT_REJECT, "Недостатъчен бюджет", null),
                headOfDept);

            assertThat(result.status()).isEqualTo(PurchaseOrderStatus.REJECTED);
        }

        @Test
        @DisplayName("Невалиден преход (DEPT_APPROVE от DRAFT) → CONFLICT")
        void invalidTransition_throwsConflict() {
            when(orderRepository.findById(draftOrder.getId())).thenReturn(Optional.of(draftOrder));

            assertThatThrownBy(() ->
                service.applyApproval(draftOrder.getId(),
                    new PurchaseApprovalRequest(PurchaseApprovalAction.DEPT_APPROVE, null, null),
                    headOfDept)
            ).isInstanceOf(ResponseStatusException.class)
             .hasMessageContaining("DRAFT");
        }

        @Test
        @DisplayName("Нямащ право потребител → FORBIDDEN")
        void wrongRole_throwsForbidden() {
            // procSpec няма PROCUREMENT_APPROVE
            assertThatThrownBy(() ->
                service.applyApproval(draftOrder.getId(),
                    new PurchaseApprovalRequest(PurchaseApprovalAction.FINANCE_APPROVE, null, "123456"),
                    procSpec)
            ).isInstanceOf(ResponseStatusException.class)
             .hasMessageContaining("permission");
        }
    }

    // -------------------------------------------------------
    // Preferred offer — само една на заявка
    // -------------------------------------------------------

    @Nested
    @DisplayName("Preferred offer")
    class PreferredOfferTests {

        @Test
        @DisplayName("markPreferred изчиства предишното preferred и маркира новото")
        void markPreferred_clearsOldAndSetsNew() {
            offer.setResourceRequest(null); // без заявка
            when(offerRepository.findById(10L)).thenReturn(Optional.of(offer));
            when(offerRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            OfferDto result = service.markPreferred(10L, procSpec);

            assertThat(result.preferred()).isTrue();
        }
    }

    // -------------------------------------------------------
    // PDF генерация
    // -------------------------------------------------------

    @Nested
    @DisplayName("PDF generation")
    class PdfTests {

        @Test
        @DisplayName("generatePdf извиква pdfGenerator и логва в одит")
        void generatePdf_callsGeneratorAndAudits() {
            when(orderRepository.findById(draftOrder.getId())).thenReturn(Optional.of(draftOrder));
            when(pdfGenerator.generate(any(), any())).thenReturn(new byte[]{1, 2, 3});

            byte[] result = service.generatePdf(draftOrder.getId(), procSpec);

            assertThat(result).containsExactly(1, 2, 3);
            verify(auditService).logEvent(eq("PURCHASE_ORDER"), any(), eq("PDF_GENERATED"),
                eq(procSpec), isNull(), eq(false), isNull());
        }
    }

    // -------------------------------------------------------
    // Helper
    // -------------------------------------------------------

    private User userWithPermissions(String username, String... permissions) {
        User user = User.builder()
            .id(UUID.randomUUID())
            .username(username)
            .build();
        Role role = Role.builder()
            .name("ROLE_TEST")
            .permissions(new HashSet<>())
            .build();
        for (String p : permissions) {
            role.getPermissions().add(Permission.builder().name(p).build());
        }
        user.setRoles(Set.of(role));
        return user;
    }
}
