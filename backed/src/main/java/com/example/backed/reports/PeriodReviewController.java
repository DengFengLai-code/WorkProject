package com.example.backed.reports;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/general-manager/period-review")
public class PeriodReviewController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;

    public PeriodReviewController(JdbcTemplate jdbcTemplate, AuthService authService) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
    }

    @GetMapping
    public Map<String, Object> overview(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate
    ) {
        requireGeneralManager(authorization);
        DateRange range = dateRange(startDate, endDate);
        List<EmployeePeriodSummary> employees = jdbcTemplate.query("""
                SELECT u.id, u.display_name, u.position_name, u.department_id,
                       COALESCE(d.name, '未分配部门') AS department_name
                  FROM sys_user u
                  LEFT JOIN department d ON d.id = u.department_id
                 WHERE u.status = 1 AND u.role_code = 'SALESPERSON'
                 ORDER BY COALESCE(d.name, '未分配部门'), u.display_name
                """, (rs, rowNum) -> employeeSummary(
                rs.getLong("id"),
                rs.getString("display_name"),
                rs.getString("position_name"),
                rs.getObject("department_id") == null ? null : rs.getLong("department_id"),
                rs.getString("department_name"),
                range
        ));

        EvaluationTotals totals = employees.stream()
                .map(EmployeePeriodSummary::evaluations)
                .reduce(EvaluationTotals.empty(), EvaluationTotals::add);
        int submittedDays = employees.stream().mapToInt(EmployeePeriodSummary::submittedDays).sum();
        return Map.of(
                "startDate", range.start(),
                "endDate", range.end(),
                "dayCount", ChronoUnit.DAYS.between(range.start(), range.end()) + 1,
                "employeeCount", employees.size(),
                "submittedDays", submittedDays,
                "evaluations", totals,
                "employees", employees
        );
    }

    private EmployeePeriodSummary employeeSummary(
            Long userId,
            String displayName,
            String positionName,
            Long departmentId,
            String departmentName,
            DateRange range
    ) {
        WorkTotals work = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) AS submitted_days,
                       COALESCE(SUM(phone_call_count), 0) AS phone_calls,
                       COALESCE(SUM(phone_call_minutes), 0) AS phone_minutes,
                       COALESCE(SUM(wechat_contact_count), 0) AS wechat_contacts,
                       COALESCE(SUM(wechat_contact_minutes), 0) AS wechat_minutes,
                       COALESCE(SUM(customer_visit_count), 0) AS customer_visits,
                       COALESCE(SUM(customer_visit_minutes), 0) AS customer_visit_minutes,
                       COALESCE(SUM(lead_search_count), 0) AS lead_searches,
                       COALESCE(SUM(lead_search_minutes), 0) AS lead_search_minutes
                  FROM sales_daily_report
                 WHERE user_id = ? AND report_date BETWEEN ? AND ?
                """, (rs, rowNum) -> new WorkTotals(
                rs.getInt("submitted_days"),
                rs.getInt("phone_calls"), rs.getInt("phone_minutes"),
                rs.getInt("wechat_contacts"), rs.getInt("wechat_minutes"),
                rs.getInt("customer_visits"), rs.getInt("customer_visit_minutes"),
                rs.getInt("lead_searches"), rs.getInt("lead_search_minutes")
        ), userId, range.start(), range.end());

        EvaluationTotals evaluations = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) AS total,
                       COALESCE(SUM(CASE WHEN rating = 'EXCELLENT' THEN 1 ELSE 0 END), 0) AS excellent,
                       COALESCE(SUM(CASE WHEN rating = 'QUALIFIED' THEN 1 ELSE 0 END), 0) AS qualified,
                       COALESCE(SUM(CASE WHEN rating = 'UNQUALIFIED' THEN 1 ELSE 0 END), 0) AS unqualified
                  FROM employee_daily_evaluation
                 WHERE user_id = ? AND evaluation_date BETWEEN ? AND ?
                """, (rs, rowNum) -> new EvaluationTotals(
                rs.getInt("total"), rs.getInt("excellent"),
                rs.getInt("qualified"), rs.getInt("unqualified")
        ), userId, range.start(), range.end());

        BusinessTotals business = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) AS business_count,
                       COALESCE(SUM(b.amount), 0) AS amount,
                       COALESCE(SUM(b.contribution_amount), 0) AS contribution_amount,
                       COALESCE(SUM(CASE WHEN b.is_completed = 1 THEN 1 ELSE 0 END), 0) AS completed_count
                  FROM sales_business_report b
                  JOIN (
                    SELECT business_key, MAX(version_no) AS version_no
                      FROM sales_business_report
                     WHERE user_id = ? AND report_date BETWEEN ? AND ?
                     GROUP BY business_key
                  ) latest
                    ON latest.business_key = b.business_key AND latest.version_no = b.version_no
                 WHERE b.user_id = ?
                """, (rs, rowNum) -> new BusinessTotals(
                rs.getInt("business_count"), rs.getInt("completed_count"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("contribution_amount")
        ), userId, range.start(), range.end(), userId);

        return new EmployeePeriodSummary(
                userId, displayName, positionName, departmentId, departmentName,
                work.submittedDays(), work.phoneCalls(), work.phoneMinutes(),
                work.wechatContacts(), work.wechatMinutes(),
                work.customerVisits(), work.customerVisitMinutes(),
                work.leadSearches(), work.leadSearchMinutes(),
                business.businessCount(), business.completedCount(), business.amount(), business.contributionAmount(),
                evaluations
        );
    }

    private DateRange dateRange(LocalDate startDate, LocalDate endDate) {
        LocalDate today = LocalDate.now();
        LocalDate end = endDate == null ? today : endDate;
        LocalDate start = startDate == null ? end.with(DayOfWeek.MONDAY) : startDate;
        if (start.isAfter(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "开始日期不能晚于结束日期");
        }
        if (ChronoUnit.DAYS.between(start, end) > 365) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "单次统计范围不能超过一年");
        }
        return new DateRange(start, end);
    }

    private void requireGeneralManager(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有总经理可以查看区间总评");
        }
    }

    private record DateRange(LocalDate start, LocalDate end) {}
    private record WorkTotals(
            int submittedDays,
            int phoneCalls,
            int phoneMinutes,
            int wechatContacts,
            int wechatMinutes,
            int customerVisits,
            int customerVisitMinutes,
            int leadSearches,
            int leadSearchMinutes
    ) {}
    private record BusinessTotals(int businessCount, int completedCount, BigDecimal amount, BigDecimal contributionAmount) {}
    public record EvaluationTotals(int total, int excellent, int qualified, int unqualified) {
        private static EvaluationTotals empty() {
            return new EvaluationTotals(0, 0, 0, 0);
        }

        private EvaluationTotals add(EvaluationTotals other) {
            return new EvaluationTotals(
                    total + other.total,
                    excellent + other.excellent,
                    qualified + other.qualified,
                    unqualified + other.unqualified
            );
        }
    }
    public record EmployeePeriodSummary(
            Long userId,
            String displayName,
            String positionName,
            Long departmentId,
            String departmentName,
            int submittedDays,
            int phoneCallCount,
            int phoneCallMinutes,
            int wechatContactCount,
            int wechatContactMinutes,
            int customerVisitCount,
            int customerVisitMinutes,
            int leadSearchCount,
            int leadSearchMinutes,
            int businessCount,
            int completedBusinessCount,
            BigDecimal amount,
            BigDecimal contributionAmount,
            EvaluationTotals evaluations
    ) {}
}
