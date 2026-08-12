package com.example.backed.admin;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/general-manager/employees")
public class EmployeeManagementController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;

    public EmployeeManagementController(JdbcTemplate jdbcTemplate, AuthService authService) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
    }

    @GetMapping
    public Map<String, Object> list(@RequestHeader("Authorization") String authorization) {
        requireGeneralManager(authorization);
        List<Map<String, Object>> all = jdbcTemplate.query("""
                SELECT u.id, u.username, u.display_name, u.role_code, u.position_name,
                       u.department_id, d.name AS department_name, u.status,
                       u.departed_at, u.created_at, u.last_login_at
                  FROM sys_user u
                  LEFT JOIN department d ON d.id = u.department_id
                 WHERE u.status IN (0, 1)
                 ORDER BY u.status DESC,
                          CASE u.role_code WHEN 'GENERAL_MANAGER' THEN 0 WHEN 'MANAGER' THEN 1 ELSE 2 END,
                          d.name, u.display_name
                """, (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    String role = rs.getString("role_code");
                    row.put("id", rs.getLong("id"));
                    row.put("username", rs.getString("username"));
                    row.put("displayName", rs.getString("display_name"));
                    row.put("role", role);
                    row.put("roleName", UserRole.valueOf(role).getDisplayName());
                    row.put("positionName", rs.getString("position_name"));
                    row.put("departmentId", rs.getObject("department_id"));
                    row.put("departmentName", rs.getString("department_name"));
                    row.put("active", rs.getInt("status") == 1);
                    row.put("departedAt", rs.getTimestamp("departed_at"));
                    row.put("createdAt", rs.getTimestamp("created_at"));
                    row.put("lastLoginAt", rs.getTimestamp("last_login_at"));
                    return row;
                });
        List<Map<String, Object>> activeEmployees = all.stream()
                .filter(row -> Boolean.TRUE.equals(row.get("active"))).toList();
        List<Map<String, Object>> departedEmployees = all.stream()
                .filter(row -> !Boolean.TRUE.equals(row.get("active"))).toList();
        return Map.of(
                "employees", activeEmployees,
                "activeEmployees", activeEmployees,
                "departedEmployees", departedEmployees
        );
    }

    @PostMapping
    public Map<String, Object> create(
            @RequestHeader("Authorization") String authorization,
            @RequestBody EmployeeRequest request
    ) {
        requireGeneralManager(authorization);
        String displayName = requiredName(request.displayName());
        UserRole role = parseEmployeeRole(request.role());
        Long departmentId = requireActiveDepartment(request.departmentId());
        String positionName = cleanPosition(request.positionName(), role);
        String initialPassword = StringUtils.hasText(request.password()) ? request.password() : "123456";
        validatePassword(initialPassword);
        ensureUsernameAvailable(displayName, null);
        try {
            jdbcTemplate.update("""
                    INSERT INTO sys_user(
                        username, password_hash, display_name, role_code,
                        position_name, department_id, status
                    ) VALUES (?, ?, ?, ?, ?, ?, 1)
                    """, displayName, authService.encodePassword(initialPassword), displayName,
                    role.name(), positionName, departmentId);
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该姓名对应的登录账号已存在");
        }
        return Map.of("message", "员工已添加，登录账号为员工真实姓名");
    }

    @PutMapping("/{userId}")
    public Map<String, Object> update(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestBody EmployeeUpdateRequest request
    ) {
        AppUser operator = requireGeneralManager(authorization);
        ManagedUser target = findManagedUser(userId);
        String displayName = requiredName(request.displayName());
        ensureUsernameAvailable(displayName, userId);

        UserRole role;
        Long departmentId;
        if (target.role() == UserRole.GENERAL_MANAGER) {
            role = UserRole.GENERAL_MANAGER;
            departmentId = null;
        } else {
            role = parseEmployeeRole(request.role());
            departmentId = requireActiveDepartment(request.departmentId());
        }
        if (operator.id().equals(userId) && role != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不能修改当前总经理账号的角色");
        }
        String positionName = cleanPosition(request.positionName(), role);
        jdbcTemplate.update("""
                UPDATE sys_user
                   SET username = ?, display_name = ?, role_code = ?,
                       position_name = ?, department_id = ?
                 WHERE id = ? AND status IN (0, 1)
                """, displayName, displayName, role.name(), positionName, departmentId, userId);
        return Map.of("message", "员工信息已更新", "username", displayName);
    }

    @PatchMapping("/{userId}/status")
    public Map<String, Object> changeStatus(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestBody StatusRequest request
    ) {
        AppUser operator = requireGeneralManager(authorization);
        if (operator.id().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不能将当前登录的总经理标记为离职");
        }
        ManagedUser target = findManagedUser(userId);
        if (target.role() == UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不能在员工列表中停用总经理账号");
        }
        boolean active = Boolean.TRUE.equals(request.active());
        if (active) {
            requireActiveDepartment(target.departmentId());
        }
        jdbcTemplate.update(
                "UPDATE sys_user SET status = ?, departed_at = ? WHERE id = ? AND status IN (0, 1)",
                active ? 1 : 0, active ? null : new java.sql.Timestamp(System.currentTimeMillis()), userId
        );
        return Map.of(
                "message", active ? "员工已恢复在职" : "员工已标记为离职",
                "active", active
        );
    }

    @PutMapping("/{userId}/password")
    public Map<String, Object> resetPassword(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestBody PasswordRequest request
    ) {
        requireGeneralManager(authorization);
        authService.resetPassword(userId, request.newPassword(), request.confirmPassword());
        return Map.of("message", "员工密码已重置");
    }

    private AppUser requireGeneralManager(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有总经理可以管理员工");
        }
        return user;
    }

    private ManagedUser findManagedUser(Long userId) {
        List<ManagedUser> users = jdbcTemplate.query("""
                SELECT id, role_code, department_id
                  FROM sys_user
                 WHERE id = ? AND status IN (0, 1)
                """, (rs, rowNum) -> new ManagedUser(
                rs.getLong("id"),
                UserRole.valueOf(rs.getString("role_code")),
                rs.getObject("department_id") == null ? null : rs.getLong("department_id")
        ), userId);
        if (users.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "员工不存在");
        return users.get(0);
    }

    private UserRole parseEmployeeRole(String role) {
        try {
            UserRole parsed = UserRole.valueOf(clean(role).toUpperCase());
            if (parsed == UserRole.GENERAL_MANAGER) throw new IllegalArgumentException();
            return parsed;
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "岗位角色只能是业务员或经理");
        }
    }

    private Long requireActiveDepartment(Long departmentId) {
        if (departmentId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择所属部门");
        }
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM department WHERE id = ? AND status = 1",
                Integer.class, departmentId
        );
        if (exists == null || exists == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "所选部门不存在或已删除");
        }
        return departmentId;
    }

    private void ensureUsernameAvailable(String username, Long excludedUserId) {
        Integer count = excludedUserId == null
                ? jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, username)
                : jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM sys_user WHERE username = ? AND id <> ?",
                        Integer.class, username, excludedUserId
                );
        if (count != null && count > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该姓名对应的登录账号已存在");
        }
    }

    private String requiredName(String value) {
        String name = clean(value);
        if (!StringUtils.hasText(name)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请填写员工真实姓名");
        }
        if (name.length() > 64) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "员工姓名不能超过 64 个字符");
        }
        return name;
    }

    private String cleanPosition(String value, UserRole role) {
        String position = clean(value);
        return StringUtils.hasText(position) ? position : role.getDisplayName();
    }

    private void validatePassword(String password) {
        if (!StringUtils.hasText(password) || password.trim().length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码至少需要 6 位");
        }
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private record ManagedUser(Long id, UserRole role, Long departmentId) {}
    public record EmployeeRequest(
            String displayName,
            String role,
            String positionName,
            Long departmentId,
            String password
    ) {}
    public record EmployeeUpdateRequest(
            String displayName,
            String role,
            String positionName,
            Long departmentId
    ) {}
    public record StatusRequest(Boolean active) {}
    public record PasswordRequest(String newPassword, String confirmPassword) {}
}
