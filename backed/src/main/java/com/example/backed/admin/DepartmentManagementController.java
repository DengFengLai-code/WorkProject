package com.example.backed.admin;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/general-manager/departments")
public class DepartmentManagementController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;

    public DepartmentManagementController(JdbcTemplate jdbcTemplate, AuthService authService) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
    }

    @GetMapping
    public Map<String, Object> list(@RequestHeader("Authorization") String authorization) {
        requireGeneralManager(authorization);
        List<Map<String, Object>> departments = jdbcTemplate.query("""
                SELECT d.id, d.name, d.created_at,
                       SUM(CASE WHEN u.status = 1 THEN 1 ELSE 0 END) AS employee_count
                  FROM department d
                  LEFT JOIN sys_user u ON u.department_id = d.id
                 WHERE d.status = 1
                 GROUP BY d.id, d.name, d.created_at
                 ORDER BY d.id
                """, (rs, rowNum) -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("name", rs.getString("name"));
                    row.put("employeeCount", rs.getLong("employee_count"));
                    row.put("createdAt", rs.getTimestamp("created_at"));
                    return row;
                });
        return Map.of("departments", departments);
    }

    @PostMapping
    public Map<String, Object> create(
            @RequestHeader("Authorization") String authorization,
            @RequestBody DepartmentRequest request
    ) {
        requireGeneralManager(authorization);
        String name = request.name() == null ? "" : request.name().trim();
        if (!StringUtils.hasText(name)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请填写部门名称");
        }
        if (name.length() > 64) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "部门名称不能超过 64 个字符");
        }
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM department WHERE name = ? AND status = 1",
                Integer.class, name
        );
        if (exists != null && exists > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "部门已存在");
        }
        jdbcTemplate.update("""
                INSERT INTO department(name, status) VALUES (?, 1)
                ON CONFLICT (name) DO UPDATE SET status = 1, updated_at = CURRENT_TIMESTAMP
                """, name);
        return Map.of("message", "部门已新增");
    }

    @DeleteMapping("/{departmentId}")
    public Map<String, Object> delete(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long departmentId
    ) {
        requireGeneralManager(authorization);
        Integer employeeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE department_id = ? AND status = 1",
                Integer.class, departmentId
        );
        if (employeeCount != null && employeeCount > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "该部门还有 " + employeeCount + " 名在职员工，请先调整员工部门"
            );
        }
        int updated = jdbcTemplate.update(
                "UPDATE department SET status = 0 WHERE id = ? AND status = 1",
                departmentId
        );
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "部门不存在或已删除");
        }
        return Map.of("message", "部门已删除");
    }

    private void requireGeneralManager(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有总经理可以管理部门");
        }
    }

    public record DepartmentRequest(String name) {}
}
