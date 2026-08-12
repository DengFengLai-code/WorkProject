package com.example.backed.auth;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest request) {
        AuthService.AuthSession session = authService.authenticate(request.username(), request.password());
        return toResponse(session.token(), session.user());
    }

    @GetMapping("/me")
    public LoginResponse me(@RequestHeader("Authorization") String authorization) {
        AppUser user = authService.requireUser(authorization);
        return toResponse(authorization.substring(7), user);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.logout(authorization);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password")
    public ResponseEntity<?> changePassword(
            @RequestHeader("Authorization") String authorization,
            @RequestBody PasswordChangeRequest request
    ) {
        AppUser user = authService.requireUser(authorization);
        try {
            authService.changePassword(user, request.oldPassword(), request.newPassword(), request.confirmPassword());
        } catch (ResponseStatusException exception) {
            String reason = exception.getReason() == null ? "密码修改失败" : exception.getReason();
            return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", reason));
        }
        return ResponseEntity.noContent().build();
    }

    private LoginResponse toResponse(String token, AppUser user) {
        return new LoginResponse(
                token,
                user.id(),
                user.username(),
                user.displayName(),
                user.role(),
                user.role().getDisplayName()
        );
    }

    public record LoginRequest(String username, String password) {}

    public record PasswordChangeRequest(String oldPassword, String newPassword, String confirmPassword) {}

    public record LoginResponse(
            String token,
            Long userId,
            String username,
            String displayName,
            UserRole role,
            String roleName
    ) {}
}
