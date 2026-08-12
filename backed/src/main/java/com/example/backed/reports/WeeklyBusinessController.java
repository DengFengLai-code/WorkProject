package com.example.backed.reports;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Weekly business summaries use the latest version written during the selected week. */
@RestController
@RequestMapping("/api/general-manager/weekly-business")
public class WeeklyBusinessController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;

    public WeeklyBusinessController(JdbcTemplate jdbcTemplate, AuthService authService) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
    }

    @GetMapping
    public Map<String, Object> overview(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate date
    ) {
        requireGeneralManager(authorization);
        WeekRange week = weekFor(date);
        List<DepartmentWeek> departments = new ArrayList<>();
        jdbcTemplate.query("""
                SELECT id, name
                  FROM department
                 WHERE status = 1
                 ORDER BY name
                """, rs -> {
            Long departmentId = rs.getLong("id");
            List<MemberWeek> members = members(departmentId, week);
            BigDecimal amount = members.stream().map(MemberWeek::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal contribution = members.stream().map(MemberWeek::contributionAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            int businessCount = members.stream().mapToInt(MemberWeek::businessCount).sum();
            departments.add(new DepartmentWeek(departmentId, rs.getString("name"), members.size(), businessCount, amount, contribution, members));
        });
        BigDecimal totalAmount = departments.stream().map(DepartmentWeek::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalContribution = departments.stream().map(DepartmentWeek::contributionAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of(
                "weekStart", week.start(),
                "weekEnd", week.end(),
                "totalAmount", totalAmount,
                "totalContributionAmount", totalContribution,
                "departments", departments
        );
    }

    @GetMapping("/users/{userId}")
    public Map<String, Object> userDetails(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestParam(required = false) LocalDate date
    ) {
        requireGeneralManager(authorization);
        WeekRange week = weekFor(date);
        List<Map<String, Object>> users = jdbcTemplate.queryForList("""
                SELECT u.id, u.display_name, u.position_name, d.name AS department_name
                  FROM sys_user u
                  LEFT JOIN department d ON d.id = u.department_id
                 WHERE u.id = ? AND u.status = 1 AND u.role_code = 'SALESPERSON'
                """, userId);
        if (users.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee not found");
        Map<String, Object> user = users.get(0);
        List<BusinessWeekRow> businesses = jdbcTemplate.query("""
                SELECT b.business_key, b.report_date, b.customer_name, b.business_type, b.unit_price,
                       b.amount, b.contribution_amount, b.expected_completion_date, b.is_completed, b.change_type
                  FROM sales_business_report b
                  JOIN (
                    SELECT business_key, MAX(version_no) AS version_no
                      FROM sales_business_report
                     WHERE user_id = ? AND report_date BETWEEN ? AND ?
                     GROUP BY business_key
                  ) current_week
                    ON current_week.business_key = b.business_key AND current_week.version_no = b.version_no
                 WHERE b.user_id = ?
                 ORDER BY b.report_date DESC, b.id DESC
                 """, (rs, rowNum) -> new BusinessWeekRow(
                    rs.getString("business_key"), rs.getDate("report_date").toLocalDate(),
                    rs.getString("customer_name"), rs.getString("business_type"), rs.getString("unit_price"),
                    rs.getBigDecimal("amount"), rs.getBigDecimal("contribution_amount"),
                    rs.getString("expected_completion_date"), rs.getBoolean("is_completed"), rs.getString("change_type")
                ), userId, week.start(), week.end(), userId);
        Summary summary = summary(userId, week);
        return Map.of(
                "userId", userId,
                "displayName", user.get("display_name"),
                "positionName", user.get("position_name"),
                "departmentName", user.get("department_name"),
                "weekStart", week.start(),
                "weekEnd", week.end(),
                "amount", summary.amount(),
                "contributionAmount", summary.contributionAmount(),
                "businessCount", summary.businessCount(),
                "businesses", businesses
        );
    }

    private List<MemberWeek> members(Long departmentId, WeekRange week) {
        return jdbcTemplate.query("""
                SELECT id, display_name, position_name
                  FROM sys_user
                 WHERE department_id = ? AND status = 1 AND role_code = 'SALESPERSON'
                 ORDER BY display_name
                """, (rs, rowNum) -> {
            Long userId = rs.getLong("id");
            Summary summary = summary(userId, week);
            return new MemberWeek(userId, rs.getString("display_name"), rs.getString("position_name"),
                    summary.businessCount(), summary.amount(), summary.contributionAmount());
        }, departmentId);
    }

    private Summary summary(Long userId, WeekRange week) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) AS business_count,
                       COALESCE(SUM(b.amount), 0) AS amount,
                       COALESCE(SUM(b.contribution_amount), 0) AS contribution_amount
                  FROM sales_business_report b
                  JOIN (
                    SELECT business_key, MAX(version_no) AS version_no
                      FROM sales_business_report
                     WHERE user_id = ? AND report_date BETWEEN ? AND ?
                     GROUP BY business_key
                  ) current_week
                    ON current_week.business_key = b.business_key AND current_week.version_no = b.version_no
                 WHERE b.user_id = ?
                 """, (rs, rowNum) -> new Summary(rs.getInt("business_count"), rs.getBigDecimal("amount"), rs.getBigDecimal("contribution_amount")),
                userId, week.start(), week.end(), userId);
    }

    private WeekRange weekFor(LocalDate date) {
        LocalDate anchor = date == null ? LocalDate.now() : date;
        return new WeekRange(anchor.with(DayOfWeek.MONDAY), anchor.with(DayOfWeek.SUNDAY));
    }

    private void requireGeneralManager(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the general manager can view weekly reports");
        }
    }

    private record WeekRange(LocalDate start, LocalDate end) {}
    private record Summary(int businessCount, BigDecimal amount, BigDecimal contributionAmount) {}
    public record MemberWeek(Long userId, String displayName, String positionName, int businessCount, BigDecimal amount, BigDecimal contributionAmount) {}
    public record DepartmentWeek(Long departmentId, String departmentName, int memberCount, int businessCount, BigDecimal amount, BigDecimal contributionAmount, List<MemberWeek> members) {}
    public record BusinessWeekRow(String businessKey, LocalDate reportDate, String customerName, String businessType, String unitPrice, BigDecimal amount, BigDecimal contributionAmount, String expectedCompletionDate, boolean completed, String changeType) {}
}
