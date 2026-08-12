package com.example.backed.reports;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import com.example.backed.sales.BusinessRecordService;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping({"/api/general-manager/reports", "/api/manager/department-reports"})
public class ReportReviewController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;
    private final ObjectMapper objectMapper;
    private final BusinessRecordService businessService;

    public ReportReviewController(JdbcTemplate jdbcTemplate, AuthService authService, ObjectMapper objectMapper, BusinessRecordService businessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
        this.objectMapper = objectMapper;
        this.businessService = businessService;
    }

    @GetMapping
    public Map<String, Object> list(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate date,
            @RequestParam(defaultValue = "SALESPERSON") String role,
            @RequestParam(defaultValue = "") String keyword
    ) {
        ReviewScope scope = requireReviewScope(authorization);
        LocalDate selectedDate = date == null ? LocalDate.now() : date;
        String normalizedRole = scope.departmentId() == null ? normalizeRoleFilter(role) : "SALESPERSON";
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase();

        List<ReportSummary> reports = new ArrayList<>();
        if (!"MANAGER".equals(normalizedRole)) reports.addAll(listSalesReports(selectedDate, scope.departmentId()));
        if (scope.departmentId() == null && !"SALESPERSON".equals(normalizedRole)) reports.addAll(listManagerReports(selectedDate));
        if (!normalizedKeyword.isEmpty()) {
            reports.removeIf(report -> !report.displayName().toLowerCase().contains(normalizedKeyword));
        }
        reports.sort((left, right) -> {
            int submittedComparison = Boolean.compare(right.submitted(), left.submitted());
            return submittedComparison != 0 ? submittedComparison : left.displayName().compareTo(right.displayName());
        });

        long submittedCount = reports.stream().filter(ReportSummary::submitted).count();
        return Map.of(
                "selectedDate", selectedDate,
                "role", normalizedRole,
                "totalCount", reports.size(),
                "submittedCount", submittedCount,
                "reports", reports
        );
    }

    @GetMapping("/{userId}/history")
    public Map<String, Object> history(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestParam(required = false) LocalDate endDate
    ) {
        ReviewScope scope = requireReviewScope(authorization);
        LocalDate selectedEndDate = endDate == null ? LocalDate.now() : endDate;
        LocalDate startDate = selectedEndDate.minusDays(4);
        ReviewedUser reviewedUser = reviewedUser(userId, scope);
        Map<LocalDate, WorkSnapshot> snapshots = reviewedUser.role() == UserRole.SALESPERSON
                ? salesHistory(userId, startDate, selectedEndDate)
                : managerHistory(userId, startDate, selectedEndDate);

        List<HistoryDay> days = new ArrayList<>();
        for (int offset = 0; offset < 5; offset++) {
            LocalDate reportDate = selectedEndDate.minusDays(offset);
            WorkSnapshot snapshot = snapshots.get(reportDate);
            days.add(snapshot == null
                    ? new HistoryDay(reportDate, false, 0, 0, 0, null, "")
                    : new HistoryDay(
                            reportDate, true, snapshot.phoneCalls(), snapshot.wechatContacts(),
                            snapshot.customerVisits(), snapshot.leadSearches(), snapshot.combinedRemark()
                    ));
        }

        return Map.of(
                "userId", reviewedUser.id(),
                "displayName", reviewedUser.displayName(),
                "role", reviewedUser.role(),
                "roleName", reviewedUser.role().getDisplayName(),
                "startDate", startDate,
                "endDate", selectedEndDate,
                "days", days
        );
    }

    @GetMapping("/{userId}/key-clients")
    public Map<String, Object> keyClients(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestParam(required = false) LocalDate date
    ) {
        ReviewScope scope = requireReviewScope(authorization);
        LocalDate selectedDate = date == null ? LocalDate.now() : date;
        ReviewedUser reviewedUser = reviewedUser(userId, scope);
        String table = reviewedUser.role() == UserRole.SALESPERSON ? "sales_daily_report" : "manager_daily_report";
        List<String> rows = jdbcTemplate.query(
                "SELECT key_service_customers FROM " + table + " WHERE user_id = ? AND report_date = ?",
                (rs, rowNum) -> rs.getString("key_service_customers"),
                userId, selectedDate
        );
        List<Map<String, Object>> customers = rows.isEmpty() ? List.of() : readCustomerJson(rows.get(0));
        return Map.of(
                "userId", reviewedUser.id(),
                "displayName", reviewedUser.displayName(),
                "role", reviewedUser.role(),
                "roleName", reviewedUser.role().getDisplayName(),
                "reportDate", selectedDate,
                "submitted", !rows.isEmpty(),
                "customers", customers
        );
    }

    @PutMapping("/{userId}/evaluation")
    public Map<String, Object> evaluate(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestParam(required = false) LocalDate date,
            @RequestBody EvaluationRequest request
    ) {
        AppUser evaluator = requireGeneralManager(authorization);
        LocalDate evaluationDate = date == null ? LocalDate.now() : date;
        ReviewedUser reviewedUser = reviewedUser(userId, new ReviewScope(null));
        String rating = request == null || request.rating() == null ? "" : request.rating().trim().toUpperCase();
        if (!List.of("EXCELLENT", "QUALIFIED", "UNQUALIFIED").contains(rating)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "评价只能选择优秀、合格或不合格");
        }
        jdbcTemplate.update("""
                INSERT INTO employee_daily_evaluation(user_id, evaluation_date, evaluator_id, rating)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE evaluator_id = VALUES(evaluator_id), rating = VALUES(rating), evaluated_at = CURRENT_TIMESTAMP
                """, reviewedUser.id(), evaluationDate, evaluator.id(), rating);
        return Map.of("message", "员工评价已保存", "rating", rating, "evaluationDate", evaluationDate);
    }

    @GetMapping("/{userId}/daily-detail")
    public Map<String, Object> dailyDetail(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestParam(required = false) LocalDate date
    ) {
        ReviewScope scope = requireReviewScope(authorization);
        LocalDate reportDate = date == null ? LocalDate.now() : date;
        ReviewedUser user = reviewedUser(userId, scope);
        String table = user.role() == UserRole.SALESPERSON ? "sales_daily_report" : "manager_daily_report";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM " + table + " WHERE user_id = ? AND report_date = ?", userId, reportDate
        );
        if (rows.isEmpty()) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("userId", user.id()); result.put("displayName", user.displayName()); result.put("role", user.role());
            result.put("roleName", user.role().getDisplayName()); result.put("reportDate", reportDate); result.put("submitted", false);
            result.put("evaluationRating", evaluationRating(user.id(), reportDate));
            result.put("workStartTime", ""); result.put("workEndTime", ""); result.put("phoneCalls", emptyWork());
            result.put("wechatContacts", emptyWork()); result.put("customerVisits", emptyWork()); result.put("leadSearches", emptyWork());
            result.put("keyServiceCustomers", List.of()); result.put("strengths", ""); result.put("improvements", ""); result.put("businesses", List.of());
            return result;
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", user.id()); result.put("displayName", user.displayName()); result.put("role", user.role());
        result.put("roleName", user.role().getDisplayName()); result.put("reportDate", reportDate); result.put("submitted", true);
        result.put("evaluationRating", evaluationRating(user.id(), reportDate));
        result.put("workStartTime", formatTime(row.get("work_start_time"))); result.put("workEndTime", formatTime(row.get("work_end_time")));
        result.put("phoneCalls", workDetail(row, "phone_call")); result.put("wechatContacts", workDetail(row, "wechat_contact"));
        result.put("customerVisits", workDetail(row, "customer_visit"));
        result.put("leadSearches", user.role() == UserRole.SALESPERSON ? workDetail(row, "lead_search") : emptyWork());
        result.put("keyServiceCustomers", readCustomerJson(String.valueOf(row.get("key_service_customers"))));
        result.put("strengths", value(row.get("strengths"))); result.put("improvements", value(row.get("improvements")));
        result.put("businesses", businessService.listLatest(user.id(), "ALL"));
        return result;
    }

    private Map<String, Object> workDetail(Map<String, Object> row, String prefix) {
        return Map.of(
                "quantity", ((Number) row.get(prefix + "_count")).intValue(),
                "durationMinutes", ((Number) row.get(prefix + "_minutes")).intValue(),
                "remark", value(row.get(prefix + "_remark"))
        );
    }

    private Map<String, Object> emptyWork() {
        return Map.of("quantity", 0, "durationMinutes", 0, "remark", "");
    }

    private String value(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String evaluationRating(Long userId, LocalDate date) {
        List<String> ratings = jdbcTemplate.query(
                "SELECT rating FROM employee_daily_evaluation WHERE user_id = ? AND evaluation_date = ?",
                (rs, rowNum) -> rs.getString("rating"), userId, date
        );
        return ratings.isEmpty() ? null : ratings.get(0);
    }

    private String formatTime(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        return text.length() > 5 ? text.substring(0, 5) : text;
    }

    private List<ReportSummary> listSalesReports(LocalDate selectedDate, Long departmentId) {
        return jdbcTemplate.query("""
                SELECT u.id, u.display_name, r.report_date, r.status, r.submitted_at,
                       r.phone_call_count, r.phone_call_minutes,
                       r.wechat_contact_count, r.wechat_contact_minutes,
                       r.customer_visit_count, r.customer_visit_minutes,
                       r.lead_search_count, r.lead_search_minutes,
                       r.phone_call_remark, r.wechat_contact_remark,
                       r.customer_visit_remark, r.lead_search_remark,
                       e.rating AS evaluation_rating, e.evaluated_at
                  FROM sys_user u
                  LEFT JOIN sales_daily_report r
                    ON r.user_id = u.id AND r.report_date = ?
                  LEFT JOIN employee_daily_evaluation e
                    ON e.user_id = u.id AND e.evaluation_date = ?
                 WHERE u.role_code = 'SALESPERSON' AND u.status = 1
                   AND (? IS NULL OR u.department_id = ?)
                """,
                (rs, rowNum) -> summaryRow(
                        rs.getLong("id"), rs.getString("display_name"), UserRole.SALESPERSON,
                        rs.getDate("report_date"), rs.getString("status"), rs.getTimestamp("submitted_at"), selectedDate,
                        new SummaryMetrics(
                                rs.getInt("phone_call_count"), rs.getInt("phone_call_minutes"),
                                rs.getInt("wechat_contact_count"), rs.getInt("wechat_contact_minutes"),
                                rs.getInt("customer_visit_count"), rs.getInt("customer_visit_minutes"),
                                rs.getInt("lead_search_count"), rs.getInt("lead_search_minutes"),
                                combineRemarks(
                                        remark("电话沟通", rs.getString("phone_call_remark")),
                                        remark("客户微信沟通", rs.getString("wechat_contact_remark")),
                                        remark("面访客户", rs.getString("customer_visit_remark")),
                                        remark("查找名单", rs.getString("lead_search_remark"))
                                )
                        ), rs.getString("evaluation_rating"), rs.getTimestamp("evaluated_at")
                ),
                selectedDate,
                selectedDate,
                departmentId,
                departmentId
        );
    }

    private List<ReportSummary> listManagerReports(LocalDate selectedDate) {
        return jdbcTemplate.query("""
                SELECT u.id, u.display_name, r.report_date, r.status, r.submitted_at,
                       r.phone_call_count, r.phone_call_minutes,
                       r.wechat_contact_count, r.wechat_contact_minutes,
                       r.customer_visit_count, r.customer_visit_minutes,
                       r.phone_call_remark, r.wechat_contact_remark, r.customer_visit_remark,
                       e.rating AS evaluation_rating, e.evaluated_at
                  FROM sys_user u
                  LEFT JOIN manager_daily_report r
                    ON r.user_id = u.id AND r.report_date = ?
                  LEFT JOIN employee_daily_evaluation e
                    ON e.user_id = u.id AND e.evaluation_date = ?
                 WHERE u.role_code = 'MANAGER' AND u.status = 1
                """,
                (rs, rowNum) -> summaryRow(
                        rs.getLong("id"), rs.getString("display_name"), UserRole.MANAGER,
                        rs.getDate("report_date"), rs.getString("status"), rs.getTimestamp("submitted_at"), selectedDate,
                        new SummaryMetrics(
                                rs.getInt("phone_call_count"), rs.getInt("phone_call_minutes"),
                                rs.getInt("wechat_contact_count"), rs.getInt("wechat_contact_minutes"),
                                rs.getInt("customer_visit_count"), rs.getInt("customer_visit_minutes"),
                                null, null,
                                combineRemarks(
                                        remark("电话沟通", rs.getString("phone_call_remark")),
                                        remark("客户微信沟通", rs.getString("wechat_contact_remark")),
                                        remark("客户拜访", rs.getString("customer_visit_remark"))
                                )
                        ), rs.getString("evaluation_rating"), rs.getTimestamp("evaluated_at")
                ),
                selectedDate,
                selectedDate
        );
    }

    private ReportSummary summaryRow(
            Long userId, String displayName, UserRole role, Date reportDate,
            String status, Timestamp submittedAt, LocalDate selectedDate, SummaryMetrics snapshot,
            String evaluationRating, Timestamp evaluatedAt
    ) {
        boolean submitted = reportDate != null;
        return new ReportSummary(
                userId, displayName, role, role.getDisplayName(), selectedDate,
                submitted, submitted ? Objects.requireNonNullElse(status, "SUBMITTED") : "NOT_SUBMITTED",
                submittedAt == null ? null : submittedAt.toLocalDateTime(),
                submitted ? snapshot.phoneCalls() : 0,
                submitted ? snapshot.phoneMinutes() : 0,
                submitted ? snapshot.wechatContacts() : 0,
                submitted ? snapshot.wechatMinutes() : 0,
                submitted ? snapshot.customerVisits() : 0,
                submitted ? snapshot.customerVisitMinutes() : 0,
                submitted ? snapshot.leadSearches() : null,
                submitted ? snapshot.leadSearchMinutes() : null,
                submitted ? snapshot.combinedRemark() : "",
                evaluationRating,
                evaluatedAt == null ? null : evaluatedAt.toLocalDateTime()
        );
    }

    private Map<LocalDate, WorkSnapshot> salesHistory(Long userId, LocalDate startDate, LocalDate endDate) {
        Map<LocalDate, WorkSnapshot> result = new LinkedHashMap<>();
        jdbcTemplate.query("""
                SELECT report_date, phone_call_count, wechat_contact_count,
                       customer_visit_count, lead_search_count,
                       phone_call_remark, wechat_contact_remark,
                       customer_visit_remark, lead_search_remark
                  FROM sales_daily_report
                 WHERE user_id = ? AND report_date BETWEEN ? AND ?
                 ORDER BY report_date DESC
                """, rs -> {
            LocalDate reportDate = rs.getDate("report_date").toLocalDate();
            result.put(reportDate, new WorkSnapshot(
                    rs.getInt("phone_call_count"), rs.getInt("wechat_contact_count"),
                    rs.getInt("customer_visit_count"), rs.getInt("lead_search_count"),
                    combineRemarks(
                            remark("电话沟通", rs.getString("phone_call_remark")),
                            remark("客户微信沟通", rs.getString("wechat_contact_remark")),
                            remark("面访客户", rs.getString("customer_visit_remark")),
                            remark("查找名单", rs.getString("lead_search_remark"))
                    )
            ));
        }, userId, startDate, endDate);
        return result;
    }

    private Map<LocalDate, WorkSnapshot> managerHistory(Long userId, LocalDate startDate, LocalDate endDate) {
        Map<LocalDate, WorkSnapshot> result = new LinkedHashMap<>();
        jdbcTemplate.query("""
                SELECT report_date, phone_call_count, wechat_contact_count,
                       customer_visit_count, phone_call_remark,
                       wechat_contact_remark, customer_visit_remark
                  FROM manager_daily_report
                 WHERE user_id = ? AND report_date BETWEEN ? AND ?
                 ORDER BY report_date DESC
                """, rs -> {
            LocalDate reportDate = rs.getDate("report_date").toLocalDate();
            result.put(reportDate, new WorkSnapshot(
                    rs.getInt("phone_call_count"), rs.getInt("wechat_contact_count"),
                    rs.getInt("customer_visit_count"), null,
                    combineRemarks(
                            remark("电话沟通", rs.getString("phone_call_remark")),
                            remark("客户微信沟通", rs.getString("wechat_contact_remark")),
                            remark("客户拜访", rs.getString("customer_visit_remark"))
                    )
            ));
        }, userId, startDate, endDate);
        return result;
    }

    private ReviewedUser reviewedUser(Long userId, ReviewScope scope) {
        List<ReviewedUser> users = jdbcTemplate.query("""
                SELECT id, display_name, role_code, department_id
                  FROM sys_user
                 WHERE id = ? AND status = 1 AND role_code IN ('SALESPERSON', 'MANAGER')
                """,
                (rs, rowNum) -> new ReviewedUser(
                        rs.getLong("id"), rs.getString("display_name"), UserRole.valueOf(rs.getString("role_code")),
                        rs.getObject("department_id") == null ? null : rs.getLong("department_id")
                ),
                userId
        );
        if (users.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "日报人员不存在");
        ReviewedUser user = users.get(0);
        if (scope.departmentId() != null && (user.role() != UserRole.SALESPERSON || !Objects.equals(scope.departmentId(), user.departmentId()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only view reports from your department");
        }
        return user;
    }

    private String normalizeRoleFilter(String role) {
        if ("ALL".equalsIgnoreCase(role)) return "ALL";
        if ("MANAGER".equalsIgnoreCase(role)) return "MANAGER";
        return "SALESPERSON";
    }

    private AppUser requireGeneralManager(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有总经理可以查看全部日报");
        }
        return user;
    }

    private ReviewScope requireReviewScope(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() == UserRole.GENERAL_MANAGER) return new ReviewScope(null);
        if (user.role() != UserRole.MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to review reports");
        }
        List<Long> departmentIds = jdbcTemplate.query(
                "SELECT department_id FROM sys_user WHERE id = ? AND status = 1 AND department_id IS NOT NULL",
                (rs, rowNum) -> rs.getLong("department_id"), user.id());
        if (departmentIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The manager has not been assigned to a department");
        }
        return new ReviewScope(departmentIds.get(0));
    }

    private String remark(String label, String value) {
        String cleaned = value == null ? "" : value.trim();
        return cleaned.isEmpty() ? "" : label + "：" + cleaned;
    }

    private String combineRemarks(String... remarks) {
        return java.util.Arrays.stream(remarks).filter(value -> !value.isEmpty()).reduce((left, right) -> left + "；" + right).orElse("");
    }

    private List<Map<String, Object>> readCustomerJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
        } catch (JacksonException exception) {
            return List.of();
        }
    }

    public record ReportSummary(
            Long userId,
            String displayName,
            UserRole role,
            String roleName,
            LocalDate reportDate,
            boolean submitted,
            String status,
            java.time.LocalDateTime submittedAt,
            int phoneCallCount,
            int phoneCallMinutes,
            int wechatContactCount,
            int wechatContactMinutes,
            int customerVisitCount,
            int customerVisitMinutes,
            Integer leadSearchCount,
            Integer leadSearchMinutes,
            String combinedRemark,
            String evaluationRating,
            java.time.LocalDateTime evaluatedAt
    ) {}

    public record HistoryDay(
            LocalDate reportDate,
            boolean submitted,
            int phoneCallCount,
            int wechatContactCount,
            int customerVisitCount,
            Integer leadSearchCount,
            String combinedRemark
    ) {}

    private record ReviewedUser(Long id, String displayName, UserRole role, Long departmentId) {}
    private record ReviewScope(Long departmentId) {}
    private record SummaryMetrics(
            int phoneCalls,
            int phoneMinutes,
            int wechatContacts,
            int wechatMinutes,
            int customerVisits,
            int customerVisitMinutes,
            Integer leadSearches,
            Integer leadSearchMinutes,
            String combinedRemark
    ) {}
    private record WorkSnapshot(int phoneCalls, int wechatContacts, int customerVisits, Integer leadSearches, String combinedRemark) {}

    public record EvaluationRequest(String rating) {}
}
