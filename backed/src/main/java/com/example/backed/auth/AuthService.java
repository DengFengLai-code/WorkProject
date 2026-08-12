package com.example.backed.auth;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private final JdbcTemplate jdbcTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final ConcurrentHashMap<String, Long> sessions = new ConcurrentHashMap<>();

    public AuthService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public AuthSession authenticate(String username, String password) {
        if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入账号和密码");
        }

        List<UserWithPassword> users = jdbcTemplate.query(
                "SELECT id, username, display_name, role_code, password_hash FROM sys_user WHERE username = ? AND status = 1",
                (rs, rowNum) -> new UserWithPassword(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("display_name"),
                        UserRole.valueOf(rs.getString("role_code")),
                        rs.getString("password_hash")
                ),
                username.trim()
        );

        if (users.isEmpty() || !passwordEncoder.matches(password, users.get(0).passwordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "账号或密码错误");
        }

        UserWithPassword user = users.get(0);
        String token = UUID.randomUUID().toString();
        sessions.put(token, user.id());
        jdbcTemplate.update("UPDATE sys_user SET last_login_at = NOW() WHERE id = ?", user.id());
        return new AuthSession(token, new AppUser(user.id(), user.username(), user.displayName(), user.role()));
    }

    public AppUser requireUser(String authorization) {
        String token = bearerToken(authorization);
        Long userId = token == null ? null : sessions.get(token);
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "登录已失效，请重新登录");
        }
        return findUser(userId);
    }

    public void logout(String authorization) {
        String token = bearerToken(authorization);
        if (token != null) sessions.remove(token);
    }

    public void changePassword(AppUser user, String oldPassword, String newPassword, String confirmPassword) {
        validateNewPassword(newPassword, confirmPassword);
        if (!StringUtils.hasText(oldPassword)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入旧密码");
        }
        String currentHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM sys_user WHERE id = ? AND status = 1",
                String.class, user.id()
        );
        if (!passwordEncoder.matches(oldPassword, currentHash)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "旧密码不正确");
        }
        jdbcTemplate.update("UPDATE sys_user SET password_hash = ? WHERE id = ? AND status = 1",
                passwordEncoder.encode(newPassword.trim()), user.id());
    }

    public void resetPassword(Long userId, String newPassword, String confirmPassword) {
        validateNewPassword(newPassword, confirmPassword);
        int updated = jdbcTemplate.update(
                "UPDATE sys_user SET password_hash = ? WHERE id = ? AND status = 1 AND role_code <> 'GENERAL_MANAGER'",
                passwordEncoder.encode(newPassword.trim()), userId
        );
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "员工不存在或已离职");
        }
    }

    public String encodePassword(String password) {
        return passwordEncoder.encode(password);
    }

    private void validateNewPassword(String newPassword, String confirmPassword) {
        if (!StringUtils.hasText(newPassword) || newPassword.trim().length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "新密码至少需要 6 位");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "两次输入的新密码不一致");
        }
    }

    private AppUser findUser(Long userId) {
        List<AppUser> users = jdbcTemplate.query(
                "SELECT id, username, display_name, role_code FROM sys_user WHERE id = ? AND status = 1",
                (rs, rowNum) -> new AppUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("display_name"),
                        UserRole.valueOf(rs.getString("role_code"))
                ),
                userId
        );
        if (users.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "账号不存在或已停用");
        return users.get(0);
    }

    private String bearerToken(String authorization) {
        if (!StringUtils.hasText(authorization) || !authorization.startsWith("Bearer ")) return null;
        return authorization.substring(7);
    }

    public record AuthSession(String token, AppUser user) {}

    private record UserWithPassword(
            Long id,
            String username,
            String displayName,
            UserRole role,
            String passwordHash
    ) {}
}
