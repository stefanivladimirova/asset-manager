package bg.assetmanager.web.controller;

import bg.assetmanager.domain.user.User;
import bg.assetmanager.service.user.UserService;
import bg.assetmanager.web.dto.user.CreateUserRequest;
import bg.assetmanager.web.dto.user.UpdateRolesRequest;
import bg.assetmanager.web.dto.user.UserSummaryDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasAuthority('USER_VIEW')")
    public List<UserSummaryDto> listUsers() {
        return userService.listAll();
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('USER_VIEW')")
    public List<String> listRoles() {
        return userService.listRoles();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('USER_VIEW')")
    public UserSummaryDto getUser(@PathVariable UUID id) {
        return userService.getById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public UserSummaryDto createUser(
            @Valid @RequestBody CreateUserRequest req,
            @AuthenticationPrincipal User actor) {
        return userService.create(req, actor);
    }

    @PutMapping("/{id}/roles")
    @PreAuthorize("hasAuthority('USER_ROLE_CHANGE')")
    public UserSummaryDto updateRoles(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateRolesRequest req,
            @AuthenticationPrincipal User actor) {
        return userService.updateRoles(id, req.roles(), actor);
    }

    @PutMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public UserSummaryDto activate(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {
        return userService.setActive(id, true, actor);
    }

    @PutMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public UserSummaryDto deactivate(
            @PathVariable UUID id,
            @AuthenticationPrincipal User actor) {
        return userService.setActive(id, false, actor);
    }
}
