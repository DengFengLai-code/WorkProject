package com.example.backed.manager;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/manager/department-employees")
public class DepartmentEmployeeController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;

    public DepartmentEmployeeController(JdbcTemplate jdbcTemplate, AuthService authService) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
    }

    @GetMapping
    public Map<String, Object> list(@RequestHeader("Authorization") String authorization) {
        ManagerScope scope = requireManagerScope(authorization);
        List<Map<String, Object>> employees = jdbcTemplate.query("""
                SELECT id, username, display_name, position_name, role_code, created_at, last_login_at
                  FROM sys_user
                 WHERE department_id = ? AND status = 1 AND role_code = 'SALESPERSON'
                 ORDER BY display_name
                """, (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("username", rs.getString("username"));
                    row.put("displayName", rs.getString("display_name"));
                    row.put("positionName", rs.getString("position_name"));
                    row.put("role", rs.getString("role_code"));
                    row.put("createdAt", rs.getTimestamp("created_at"));
                    row.put("lastLoginAt", rs.getTimestamp("last_login_at"));
                    return row;
                }, scope.departmentId());
        return Map.of(
                "departmentId", scope.departmentId(),
                "departmentName", scope.departmentName(),
                "employees", employees
        );
    }

    @PutMapping("/{userId}/password")
    public Map<String, Object> resetPassword(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestBody PasswordRequest request
    ) {
        ManagerScope scope = requireManagerScope(authorization);
        Integer allowed = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                  FROM sys_user
                 WHERE id = ? AND department_id = ?
                   AND status = 1 AND role_code = 'SALESPERSON'
                """, Integer.class, userId, scope.departmentId());
        if (allowed == null || allowed == 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只能重置本部门在职业务员的密码");
        }
        authService.resetPassword(userId, request.newPassword(), request.confirmPassword());
        return Map.of("message", "员工密码已重置");
    }

    private ManagerScope requireManagerScope(String authorization) {
        AppUser manager = authService.requireUser(authorization);
        if (manager.role() != UserRole.MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有经理可以查看本部门员工");
        }
        List<ManagerScope> scopes = jdbcTemplate.query("""
                SELECT u.department_id, d.name
                  FROM sys_user u
                  JOIN department d ON d.id = u.department_id AND d.status = 1
                 WHERE u.id = ? AND u.status = 1
                """, (rs, rowNum) -> new ManagerScope(
                rs.getLong("department_id"), rs.getString("name")
        ), manager.id());
        if (scopes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "当前经理尚未分配有效部门");
        }
        return scopes.get(0);
    }

    private record ManagerScope(Long departmentId, String departmentName) {}
    public record PasswordRequest(String newPassword, String confirmPassword) {}
}
