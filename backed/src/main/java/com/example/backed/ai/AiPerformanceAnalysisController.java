package com.example.backed.ai;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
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

@RestController
@RequestMapping("/api/general-manager/ai-analysis")
public class AiPerformanceAnalysisController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;
    private final AiAnalysisClient aiAnalysisClient;

    public AiPerformanceAnalysisController(
            JdbcTemplate jdbcTemplate,
            AuthService authService,
            AiAnalysisClient aiAnalysisClient
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
        this.aiAnalysisClient = aiAnalysisClient;
    }

    @GetMapping("/overall")
    public Map<String, Object> overall(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate date
    ) {
        requireGeneralManager(authorization);
        LocalDate selectedDate = date == null ? LocalDate.now() : date;
        List<Map<String, Object>> members = overallMembers(selectedDate);
        int submittedCount = (int) members.stream().filter(member -> (boolean) member.get("submitted")).count();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("analysisDate", selectedDate);
        data.put("scope", "salesperson overall performance analysis");
        data.put("teamSummary", Map.of(
                "salespersonCount", members.size(),
                "submittedCount", submittedCount,
                "notSubmittedCount", members.size() - submittedCount,
                "totalPhoneCalls", sum(members, "phoneCalls"),
                "totalWechatContacts", sum(members, "wechatContacts"),
                "totalCustomerVisits", sum(members, "customerVisits"),
                "totalLeadSearches", sum(members, "leadSearches")
        ));
        data.put("members", members);
        AiAnalysisClient.AnalysisResult result = aiAnalysisClient.analyse("overall", data);
        return Map.of("date", selectedDate, "content", result.content(), "model", result.model());
    }

    @GetMapping("/individual/{userId}")
    public Map<String, Object> individual(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate
    ) {
        requireGeneralManager(authorization);
        LocalDate selectedEndDate = endDate == null ? LocalDate.now() : endDate;
        LocalDate selectedStartDate = startDate == null ? selectedEndDate.minusDays(4) : startDate;
        validateRange(selectedStartDate, selectedEndDate);
        ReviewedUser user = reviewedUser(userId);
        List<Map<String, Object>> days = individualDays(user, selectedStartDate, selectedEndDate);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scope", "individual performance analysis for selected date range");
        data.put("employee", Map.of("name", user.displayName(), "role", user.role().getDisplayName()));
        data.put("startDate", selectedStartDate);
        data.put("endDate", selectedEndDate);
        data.put("days", days);
        AiAnalysisClient.AnalysisResult result = aiAnalysisClient.analyse("individual", data);
        return Map.of("userId", user.id(), "startDate", selectedStartDate, "endDate", selectedEndDate, "content", result.content(), "model", result.model());
    }

    private List<Map<String, Object>> overallMembers(LocalDate selectedDate) {
        String sql = "SELECT u.id, u.display_name, r.report_date, "
                + "r.phone_call_count, r.phone_call_minutes, r.wechat_contact_count, r.wechat_contact_minutes, "
                + "r.customer_visit_count, r.customer_visit_minutes, r.lead_search_count, r.lead_search_minutes, "
                + "r.phone_call_remark, r.wechat_contact_remark, r.customer_visit_remark, r.lead_search_remark "
                + "FROM sys_user u LEFT JOIN sales_daily_report r ON r.user_id = u.id AND r.report_date = ? "
                + "WHERE u.role_code = 'SALESPERSON' AND u.status = 1 ORDER BY u.display_name";
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            boolean submitted = rs.getDate("report_date") != null;
            int phoneCalls = submitted ? rs.getInt("phone_call_count") : 0;
            int wechatContacts = submitted ? rs.getInt("wechat_contact_count") : 0;
            int customerVisits = submitted ? rs.getInt("customer_visit_count") : 0;
            int leadSearches = submitted ? rs.getInt("lead_search_count") : 0;
            Map<String, Object> member = new LinkedHashMap<>();
            member.put("name", rs.getString("display_name"));
            member.put("submitted", submitted);
            member.put("phoneCalls", phoneCalls);
            member.put("phoneCallMinutes", submitted ? rs.getInt("phone_call_minutes") : 0);
            member.put("wechatContacts", wechatContacts);
            member.put("wechatContactMinutes", submitted ? rs.getInt("wechat_contact_minutes") : 0);
            member.put("customerVisits", customerVisits);
            member.put("customerVisitMinutes", submitted ? rs.getInt("customer_visit_minutes") : 0);
            member.put("leadSearches", leadSearches);
            member.put("leadSearchMinutes", submitted ? rs.getInt("lead_search_minutes") : 0);
            member.put("totalWorkCount", phoneCalls + wechatContacts + customerVisits + leadSearches);
            member.put("remarks", submitted ? combineRemarks(
                    remark("\\u7535\\u8bdd\\u6c9f\\u901a", rs.getString("phone_call_remark")),
                    remark("\\u5ba2\\u6237\\u5fae\\u4fe1\\u6c9f\\u901a", rs.getString("wechat_contact_remark")),
                    remark("\\u5ba2\\u6237\\u62dc\\u8bbf", rs.getString("customer_visit_remark")),
                    remark("\\u67e5\\u627e\\u540d\\u5355", rs.getString("lead_search_remark"))
            ) : "");
            return member;
        }, selectedDate);
    }

    private List<Map<String, Object>> individualDays(ReviewedUser user, LocalDate startDate, LocalDate endDate) {
        String table = user.role() == UserRole.SALESPERSON ? "sales_daily_report" : "manager_daily_report";
        String leadColumns = user.role() == UserRole.SALESPERSON
                ? "lead_search_count, lead_search_minutes, lead_search_remark"
                : "0 AS lead_search_count, 0 AS lead_search_minutes, '' AS lead_search_remark";
        String sql = "SELECT report_date, phone_call_count, phone_call_minutes, wechat_contact_count, "
                + "wechat_contact_minutes, customer_visit_count, customer_visit_minutes, " + leadColumns
                + ", phone_call_remark, wechat_contact_remark, customer_visit_remark FROM " + table
                + " WHERE user_id = ? AND report_date BETWEEN ? AND ?";
        Map<LocalDate, Map<String, Object>> submittedRows = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", rs.getDate("report_date").toLocalDate());
            row.put("submitted", true);
            row.put("phoneCalls", rs.getInt("phone_call_count"));
            row.put("phoneCallMinutes", rs.getInt("phone_call_minutes"));
            row.put("wechatContacts", rs.getInt("wechat_contact_count"));
            row.put("wechatContactMinutes", rs.getInt("wechat_contact_minutes"));
            row.put("customerVisits", rs.getInt("customer_visit_count"));
            row.put("customerVisitMinutes", rs.getInt("customer_visit_minutes"));
            row.put("leadSearches", rs.getInt("lead_search_count"));
            row.put("leadSearchMinutes", rs.getInt("lead_search_minutes"));
            row.put("remarks", combineRemarks(
                    remark("\\u7535\\u8bdd\\u6c9f\\u901a", rs.getString("phone_call_remark")),
                    remark("\\u5ba2\\u6237\\u5fae\\u4fe1\\u6c9f\\u901a", rs.getString("wechat_contact_remark")),
                    remark("\\u5ba2\\u6237\\u62dc\\u8bbf", rs.getString("customer_visit_remark")),
                    remark("\\u67e5\\u627e\\u540d\\u5355", rs.getString("lead_search_remark"))
            ));
            submittedRows.put(rs.getDate("report_date").toLocalDate(), row);
        }, user.id(), startDate, endDate);

        List<Map<String, Object>> result = new ArrayList<>();
        for (LocalDate currentDate = endDate; !currentDate.isBefore(startDate); currentDate = currentDate.minusDays(1)) {
            result.add(submittedRows.getOrDefault(currentDate, Map.of("date", currentDate, "submitted", false)));
        }
        return result;
    }

    private void validateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must not be after end date");
        }
        if (startDate.isBefore(endDate.minusDays(365))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Analysis date range cannot exceed one year");
        }
    }

    private ReviewedUser reviewedUser(Long userId) {
        String sql = "SELECT id, display_name, role_code FROM sys_user "
                + "WHERE id = ? AND status = 1 AND role_code IN ('SALESPERSON', 'MANAGER')";
        List<ReviewedUser> users = jdbcTemplate.query(sql, (rs, rowNum) -> new ReviewedUser(
                rs.getLong("id"), rs.getString("display_name"), UserRole.valueOf(rs.getString("role_code"))
        ), userId);
        if (users.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Report user was not found");
        }
        return users.get(0);
    }

    private int sum(List<Map<String, Object>> rows, String key) {
        return rows.stream().mapToInt(row -> ((Number) row.get(key)).intValue()).sum();
    }

    private void requireGeneralManager(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the general manager can use AI performance analysis");
        }
    }

    private String remark(String label, String value) {
        String cleaned = value == null ? "" : value.trim();
        return cleaned.isEmpty() ? "" : label + ": " + cleaned;
    }

    private String combineRemarks(String... remarks) {
        return java.util.Arrays.stream(remarks)
                .filter(value -> !value.isEmpty())
                .reduce((left, right) -> left + "; " + right)
                .orElse("");
    }

    private record ReviewedUser(Long id, String displayName, UserRole role) {}
}
