package lk.aasana.auth.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.aasana.auth.dto.AuthDtos.ProfileUpdate;
import lk.aasana.auth.dto.AuthDtos.RoleUpdate;
import lk.aasana.auth.dto.AuthDtos.UserPage;
import lk.aasana.auth.dto.AuthDtos.UserView;
import lk.aasana.auth.service.UserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping("/api/users/me")
    @PreAuthorize("isAuthenticated()")
    public UserView profile(Authentication principal) {
        return users.profile(UUID.fromString(principal.getName()));
    }

    @PatchMapping("/api/users/me")
    @PreAuthorize("isAuthenticated()")
    public UserView updateProfile(Authentication principal, @Valid @RequestBody ProfileUpdate update) {
        return users.updateProfile(UUID.fromString(principal.getName()), update);
    }

    @GetMapping("/api/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    public UserPage list(@RequestParam(defaultValue = "0") @Min(0) int page,
                         @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return users.users(page, size);
    }

    @PatchMapping("/api/admin/users/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public UserView changeRole(@PathVariable UUID id, @Valid @RequestBody RoleUpdate request) {
        return users.changeRole(id, request.role());
    }
}
