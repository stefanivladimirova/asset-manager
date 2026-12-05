package bg.assetmanager.service.request;

import bg.assetmanager.domain.request.RequestPriority;
import bg.assetmanager.domain.request.RequestStatus;
import bg.assetmanager.domain.request.ResourceRequest;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.request.ResourceRequestRepository;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.request.ApprovalActionDto;
import bg.assetmanager.web.dto.request.ApprovalActionDto.ApprovalAction;
import bg.assetmanager.web.dto.request.CreateRequestDto;
import bg.assetmanager.web.dto.request.RequestDetailDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ResourceRequestService")
class ResourceRequestServiceTest {

    @Mock ResourceRequestRepository requestRepository;
    @Mock AuditService auditService;
    @Spy  ObjectMapper objectMapper;

    @InjectMocks ResourceRequestService service;

    private User teacher;
    private User headOfDept;
    private ResourceRequest submittedRequest;

    @BeforeEach
    void setUp() {
        teacher = User.builder()
            .id(UUID.randomUUID())
            .username("prof_ivanov")
            .fullName("Иван Иванов")
            .department("Компютърни науки")
            .build();
        // Даваме му REQUEST_SUBMIT право
        mockPermissions(teacher, "REQUEST_SUBMIT");

        headOfDept = User.builder()
            .id(UUID.randomUUID())
            .username("head_petrov")
            .fullName("Петър Петров")
            .department("Компютърни науки")
            .build();
        mockPermissions(headOfDept, "REQUEST_APPROVE_DEPT", "REQUEST_VIEW_ALL");

        submittedRequest = ResourceRequest.builder()
            .id(UUID.randomUUID())
            .requester(teacher)
            .purpose("Курс по машинно обучение")
            .requiredRamGb(128)
            .requiredCpu(16)
            .requiredDiskGb(2000)
            .priority(RequestPriority.HIGH)
            .status(RequestStatus.SUBMITTED)
            .approvalHistory("[]")
            .build();
        submittedRequest.setContentHash(service.computeHash(submittedRequest));
    }

    // -------------------------------------------------------
    // CREATE
    // -------------------------------------------------------

    @Nested
    @DisplayName("create()")
    class CreateTests {

        @Test
        @DisplayName("Успешно създаване изчислява contentHash")
        void create_computesContentHash() {
            CreateRequestDto dto = new CreateRequestDto(
                "Курс по ML", "Компютърни науки", 16, 128, 2000, 30,
                RequestPriority.HIGH, "Необходимо за курса",
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 6, 30)
            );

            when(requestRepository.save(any())).thenAnswer(inv -> {
                ResourceRequest r = inv.getArgument(0);
                if (r.getId() == null) {
                    // Симулираме JPA id генерация
                    var field = ResourceRequest.class.getDeclaredField("id");
                    field.setAccessible(true);
                    field.set(r, UUID.randomUUID());
                }
                return r;
            });

            RequestDetailDto result = service.create(dto, teacher);

            assertThat(result.contentHash()).isNotNull().hasSize(64); // SHA-256 hex = 64 chars
            assertThat(result.status()).isEqualTo(RequestStatus.SUBMITTED);
            assertThat(result.requesterUsername()).isEqualTo("prof_ivanov");
        }

        @Test
        @DisplayName("Еднакво съдържание → еднакъв hash")
        void create_sameContentProducesSameHash() {
            CreateRequestDto dto1 = new CreateRequestDto(
                "Курс по ML", "КН", 8, 64, 500, 20,
                RequestPriority.MEDIUM, null, null, null
            );
            CreateRequestDto dto2 = new CreateRequestDto(
                "Курс по ML", "КН", 8, 64, 500, 20,
                RequestPriority.MEDIUM, null, null, null
            );

            when(requestRepository.save(any())).thenAnswer(inv -> {
                ResourceRequest r = inv.getArgument(0);
                if (r.getId() == null) {
                    var field = ResourceRequest.class.getDeclaredField("id");
                    field.setAccessible(true);
                    field.set(r, UUID.randomUUID());
                }
                return r;
            });

            RequestDetailDto r1 = service.create(dto1, teacher);
            RequestDetailDto r2 = service.create(dto2, teacher);

            assertThat(r1.contentHash()).isEqualTo(r2.contentHash());
        }
    }

    // -------------------------------------------------------
    // APPROVAL WORKFLOW
    // -------------------------------------------------------

    @Nested
    @DisplayName("applyAction()")
    class ApprovalTests {

        @Test
        @DisplayName("HEAD_OF_DEPT може да започне преглед → REVIEWING")
        void startReview_movesToReviewing() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));
            when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            RequestDetailDto result = service.applyAction(id,
                new ApprovalActionDto(ApprovalAction.START_REVIEW, null), headOfDept);

            assertThat(result.status()).isEqualTo(RequestStatus.REVIEWING);
        }

        @Test
        @DisplayName("Одобрение от REVIEWING → APPROVED")
        void approve_fromReviewing_movesToApproved() {
            submittedRequest.setStatus(RequestStatus.REVIEWING);
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));
            when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            RequestDetailDto result = service.applyAction(id,
                new ApprovalActionDto(ApprovalAction.APPROVE, "Одобрено"), headOfDept);

            assertThat(result.status()).isEqualTo(RequestStatus.APPROVED);
        }

        @Test
        @DisplayName("Отказ от SUBMITTED → REJECTED")
        void reject_fromSubmitted_movesToRejected() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));
            when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            RequestDetailDto result = service.applyAction(id,
                new ApprovalActionDto(ApprovalAction.REJECT, "Няма капацитет"), headOfDept);

            assertThat(result.status()).isEqualTo(RequestStatus.REJECTED);
        }

        @Test
        @DisplayName("Директно APPROVE от SUBMITTED → CONFLICT (невалиден преход)")
        void approve_fromSubmitted_throwsConflict() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));

            assertThatThrownBy(() ->
                service.applyAction(id,
                    new ApprovalActionDto(ApprovalAction.APPROVE, null), headOfDept)
            ).isInstanceOf(ResponseStatusException.class)
             .hasMessageContaining("APPROVE");
        }

        @Test
        @DisplayName("Teacher не може да одобрява → FORBIDDEN")
        void approve_byTeacher_throwsForbidden() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));

            assertThatThrownBy(() ->
                service.applyAction(id,
                    new ApprovalActionDto(ApprovalAction.APPROVE, null), teacher)
            ).isInstanceOf(ResponseStatusException.class)
             .hasMessageContaining("permissions");
        }

        @Test
        @DisplayName("Approval history се попълва при всяко действие")
        void applyAction_appendsToApprovalHistory() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));
            when(requestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            service.applyAction(id,
                new ApprovalActionDto(ApprovalAction.START_REVIEW, "Взето за разглеждане"), headOfDept);

            // approvalHistory не трябва да е "[]" след действието
            assertThat(submittedRequest.getApprovalHistory()).contains("START_REVIEW");
            assertThat(submittedRequest.getApprovalHistory()).contains("head_petrov");
        }
    }

    // -------------------------------------------------------
    // ACCESS CONTROL
    // -------------------------------------------------------

    @Nested
    @DisplayName("getById() — access control")
    class AccessControlTests {

        @Test
        @DisplayName("Собственик вижда своята заявка")
        void getById_owner_canView() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));

            assertThatNoException().isThrownBy(() -> service.getById(id, teacher));
        }

        @Test
        @DisplayName("HEAD_OF_DEPT вижда всяка заявка")
        void getById_headOfDept_canViewAny() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));

            assertThatNoException().isThrownBy(() -> service.getById(id, headOfDept));
        }

        @Test
        @DisplayName("Друг потребител без REQUEST_VIEW_ALL → FORBIDDEN")
        void getById_otherUser_throwsForbidden() {
            User stranger = User.builder().id(UUID.randomUUID()).username("stranger").build();
            mockPermissions(stranger, "REQUEST_SUBMIT");

            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));

            assertThatThrownBy(() -> service.getById(id, stranger))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Access denied");
        }
    }

    // -------------------------------------------------------
    // EXPORT
    // -------------------------------------------------------

    @Nested
    @DisplayName("export()")
    class ExportTests {

        @Test
        @DisplayName("JSON export съдържа checksum")
        void exportJson_containsChecksum() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));

            var result = service.exportAsJson(id, teacher);

            assertThat(result.exportChecksum()).isNotNull().hasSize(64);
            assertThat(result.json()).contains("purpose");
        }

        @Test
        @DisplayName("CSV export съдържа header и данните")
        void exportCsv_containsHeaderAndData() {
            UUID id = submittedRequest.getId();
            when(requestRepository.findById(id)).thenReturn(Optional.of(submittedRequest));

            String csv = service.exportAsCsv(id, teacher);

            assertThat(csv).startsWith("id,requester,department");
            assertThat(csv).contains("prof_ivanov");
        }
    }

    // -------------------------------------------------------
    // Helper: mock permissions за User без БД
    // -------------------------------------------------------

    private void mockPermissions(User user, String... permissions) {
        var role = bg.assetmanager.domain.user.Role.builder()
            .name("ROLE_TEST")
            .permissions(new java.util.HashSet<>())
            .build();
        for (String p : permissions) {
            role.getPermissions().add(
                bg.assetmanager.domain.user.Permission.builder().name(p).build()
            );
        }
        user.setRoles(Set.of(role));
    }
}
