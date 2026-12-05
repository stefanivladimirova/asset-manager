package bg.assetmanager.service.security;

import bg.assetmanager.domain.audit.AuditLog;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.audit.AuditLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logEvent(String entityType, String entityId, String action,
                         User performedBy, String ipAddress, boolean mfaVerified,
                         String description) {
        AuditLog entry = AuditLog.builder()
                .entityType(entityType)
                .entityId(entityId)
                .action(action)
                .performedBy(performedBy != null ? performedBy.getId() : null)
                .performedByUsername(performedBy != null ? performedBy.getUsername() : null)
                .ipAddress(ipAddress)
                .mfaVerified(mfaVerified)
                .description(description)
                .build();
        auditLogRepository.save(entry);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logChange(String entityType, String entityId, String action,
                          User performedBy, String ipAddress, boolean mfaVerified,
                          Object oldValue, Object newValue) {
        AuditLog entry = AuditLog.builder()
                .entityType(entityType)
                .entityId(entityId)
                .action(action)
                .performedBy(performedBy != null ? performedBy.getId() : null)
                .performedByUsername(performedBy != null ? performedBy.getUsername() : null)
                .ipAddress(ipAddress)
                .mfaVerified(mfaVerified)
                .oldValue(toJson(oldValue))
                .newValue(toJson(newValue))
                .build();
        auditLogRepository.save(entry);
    }

    public void logLoginSuccess(User user, String ipAddress) {
        logEvent("USER", user.getId().toString(), "LOGIN_SUCCESS", user, ipAddress, false, null);
    }

    public void logLoginFailure(String username, String ipAddress) {
        AuditLog entry = AuditLog.builder()
                .entityType("USER")
                .action("LOGIN_FAILURE")
                .performedByUsername(username)
                .ipAddress(ipAddress)
                .description("Failed login attempt for username: " + username)
                .build();
        auditLogRepository.save(entry);
    }

    private String toJson(Object obj) {
        if (obj == null) return null;
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize audit value", e);
            return obj.toString();
        }
    }
}

