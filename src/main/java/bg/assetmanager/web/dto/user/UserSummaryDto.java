package bg.assetmanager.web.dto.user;

import bg.assetmanager.domain.user.User;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public record UserSummaryDto(
        UUID id,
        String username,
        String email,
        String fullName,
        String department,
        boolean active,
        boolean mfaEnabled,
        Set<String> roles,
        Instant lastLoginAt,
        Instant createdAt
) {
    public static UserSummaryDto from(User u) {
        return new UserSummaryDto(
                u.getId(),
                u.getUsername(),
                u.getEmail(),
                u.getFullName(),
                u.getDepartment(),
                u.isActive(),
                u.isMfaEnabled(),
                u.getRoles().stream().map(r -> r.getName()).collect(Collectors.toSet()),
                u.getLastLoginAt(),
                u.getCreatedAt()
        );
    }
}
