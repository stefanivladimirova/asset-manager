package bg.assetmanager.service.user;

import bg.assetmanager.domain.user.Role;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.user.RoleRepository;
import bg.assetmanager.repository.user.UserRepository;
import bg.assetmanager.service.security.AuditService;
import bg.assetmanager.web.dto.user.CreateUserRequest;
import bg.assetmanager.web.dto.user.UserSummaryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public List<UserSummaryDto> listAll() {
        return userRepository.findAll().stream()
                .map(UserSummaryDto::from)
                .collect(Collectors.toList());
    }

    public UserSummaryDto getById(UUID id) {
        return UserSummaryDto.from(findOrThrow(id));
    }

    @Transactional
    public UserSummaryDto create(CreateUserRequest req, User actor) {
        if (userRepository.existsByUsername(req.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
        if (userRepository.existsByEmail(req.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }

        Set<Role> roles = resolveRoles(req.roles());

        User user = User.builder()
                .username(req.username())
                .email(req.email())
                .passwordHash(passwordEncoder.encode(req.password()))
                .fullName(req.fullName())
                .department(req.department())
                .roles(roles)
                .active(true)
                .forcePasswordChange(true)
                .build();

        userRepository.save(user);
        auditService.logEvent("USER", user.getId().toString(), "USER_CREATE", actor, null, false,
                "{\"username\":\"" + user.getUsername() + "\"}");
        return UserSummaryDto.from(user);
    }

    @Transactional
    public UserSummaryDto updateRoles(UUID id, Set<String> roleNames, User actor) {
        User user = findOrThrow(id);
        Set<Role> roles = resolveRoles(roleNames);
        user.setRoles(roles);
        userRepository.save(user);
        auditService.logEvent("USER", id.toString(), "USER_ROLE_CHANGE", actor, null, false,
                "{\"roles\":" + roleNames + "}");
        return UserSummaryDto.from(user);
    }

    @Transactional
    public UserSummaryDto setActive(UUID id, boolean active, User actor) {
        User user = findOrThrow(id);
        if (actor.getId().equals(id)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot deactivate your own account");
        }
        user.setActive(active);
        userRepository.save(user);
        auditService.logEvent("USER", id.toString(), active ? "USER_ACTIVATE" : "USER_DEACTIVATE",
                actor, null, false, null);
        return UserSummaryDto.from(user);
    }

    public List<String> listRoles() {
        return roleRepository.findAll().stream()
                .map(Role::getName)
                .sorted()
                .collect(Collectors.toList());
    }

    private User findOrThrow(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private Set<Role> resolveRoles(Set<String> names) {
        if (names == null || names.isEmpty()) return Set.of();
        Set<Role> found = roleRepository.findByNameIn(names);
        if (found.size() != names.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "One or more roles not found");
        }
        return found;
    }
}
