package com.example.backed.sales;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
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
@RequestMapping("/api/sales/reports")
public class SalesReportController {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final AuthService authService;
    private final BusinessRecordService businessService;

    public SalesReportController(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, AuthService authService, BusinessRecordService businessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.authService = authService;
        this.businessService = businessService;
    }

    @PostMapping
    @Transactional
    public Map<String, Object> submit(
            @RequestHeader("Authorization") String authorization,
            @RequestBody SalesReportRequest request
    ) {
        AppUser user = requireSalesperson(authorization);
        validate(request);

        String keyCustomers = writeJson(safeList(request.keyServiceCustomers()));
        DailyWork phone = safeWork(request.phoneCalls());
        DailyWork wechat = safeWork(request.wechatContacts());
        DailyWork visit = safeWork(request.customerVisits());
        DailyWork leads = safeWork(request.leadSearches());

        jdbcTemplate.update("""
                INSERT INTO sales_daily_report(
                    user_id, report_date, work_start_time, work_end_time,
                    phone_call_count, phone_call_minutes, phone_call_remark,
                    wechat_contact_count, wechat_contact_minutes, wechat_contact_remark,
                    customer_visit_count, customer_visit_minutes, customer_visit_remark,
                    lead_search_count, lead_search_minutes, lead_search_remark,
                    strengths, improvements,
                    key_service_customers, status, submitted_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), 'SUBMITTED', CURRENT_TIMESTAMP)
                ON CONFLICT (user_id, report_date) DO UPDATE SET
                    work_start_time = EXCLUDED.work_start_time, work_end_time = EXCLUDED.work_end_time,
                    phone_call_count = EXCLUDED.phone_call_count, phone_call_minutes = EXCLUDED.phone_call_minutes, phone_call_remark = EXCLUDED.phone_call_remark,
                    wechat_contact_count = EXCLUDED.wechat_contact_count, wechat_contact_minutes = EXCLUDED.wechat_contact_minutes, wechat_contact_remark = EXCLUDED.wechat_contact_remark,
                    customer_visit_count = EXCLUDED.customer_visit_count, customer_visit_minutes = EXCLUDED.customer_visit_minutes, customer_visit_remark = EXCLUDED.customer_visit_remark,
                    lead_search_count = EXCLUDED.lead_search_count, lead_search_minutes = EXCLUDED.lead_search_minutes, lead_search_remark = EXCLUDED.lead_search_remark,
                    strengths = EXCLUDED.strengths, improvements = EXCLUDED.improvements,
                    key_service_customers = EXCLUDED.key_service_customers, status = 'SUBMITTED', submitted_at = CURRENT_TIMESTAMP
                """,
                user.id(), request.reportDate(), Time.valueOf(request.workStartTime()), Time.valueOf(request.workEndTime()),
                phone.quantity(), phone.durationMinutes(), phone.remark(),
                wechat.quantity(), wechat.durationMinutes(), wechat.remark(),
                visit.quantity(), visit.durationMinutes(), visit.remark(),
                leads.quantity(), leads.durationMinutes(), leads.remark(),
                clean(request.strengths()), clean(request.improvements()),
                keyCustomers
        );

        int updatedCount = 0;
        int insertedVersionCount = 0;
        int updatedTodayCount = 0;
        for (ExistingBusinessInput existing : safeList(request.existingBusinesses())) {
            BusinessRecordService.UpdateResult updateResult = businessService.saveUpdate(
                    user.id(), request.reportDate(), existing.businessKey(), existing.business()
            );
            if (updateResult != BusinessRecordService.UpdateResult.UNCHANGED) {
                updatedCount++;
            }
            if (updateResult == BusinessRecordService.UpdateResult.INSERTED_VERSION) insertedVersionCount++;
            if (updateResult == BusinessRecordService.UpdateResult.UPDATED_TODAY) updatedTodayCount++;
        }
        int newCount = 0;
        for (BusinessRecordService.BusinessInput newBusiness : safeList(request.newBusinesses())) {
            businessService.appendNew(user.id(), request.reportDate(), newBusiness);
            newCount++;
        }

        return Map.of(
                "message", "日报提交成功",
                "reportDate", request.reportDate(),
                "status", "SUBMITTED",
                "updatedBusinesses", updatedCount,
                "insertedBusinessVersions", insertedVersionCount,
                "sameDayUpdatedBusinesses", updatedTodayCount,
                "newBusinesses", newCount
        );
    }

    @GetMapping
    public Map<String, Object> get(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate date
    ) {
        AppUser user = requireSalesperson(authorization);
        LocalDate reportDate = date == null ? LocalDate.now() : date;

        List<Map<String, Object>> dailyRows = jdbcTemplate.queryForList(
                "SELECT * FROM sales_daily_report WHERE user_id = ? AND report_date = ?",
                user.id(), reportDate
        );
        if (dailyRows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "当天还没有提交日报");

        Map<String, Object> daily = dailyRows.get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reportDate", reportDate);
        result.put("workStartTime", formatTime(daily.get("work_start_time")));
        result.put("workEndTime", formatTime(daily.get("work_end_time")));
        result.put("phoneCalls", workFrom(daily, "phone_call"));
        result.put("wechatContacts", workFrom(daily, "wechat_contact"));
        result.put("customerVisits", workFrom(daily, "customer_visit"));
        result.put("leadSearches", workFrom(daily, "lead_search"));
        result.put("strengths", daily.get("strengths") == null ? "" : daily.get("strengths"));
        result.put("improvements", daily.get("improvements") == null ? "" : daily.get("improvements"));
        result.put("keyServiceCustomers", readJson(String.valueOf(daily.get("key_service_customers"))));
        result.put("existingBusinesses", businessService.listLatest(user.id(), "OPEN"));
        result.put("newBusinesses", List.of());
        return result;
    }

    @GetMapping("/history")
    public Map<String, Object> history(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate
    ) {
        AppUser user = requireSalesperson(authorization);
        LocalDate selectedEndDate = endDate == null ? LocalDate.now() : endDate;
        LocalDate selectedStartDate = startDate == null ? selectedEndDate.minusDays(29) : startDate;
        validateHistoryRange(selectedStartDate, selectedEndDate);
        List<SalesHistorySummary> reports = jdbcTemplate.query("""
                SELECT report_date,
                       phone_call_count, phone_call_minutes,
                       wechat_contact_count, wechat_contact_minutes,
                       customer_visit_count, customer_visit_minutes,
                       lead_search_count, lead_search_minutes,
                       phone_call_remark, wechat_contact_remark,
                       customer_visit_remark, lead_search_remark,
                       submitted_at
                  FROM sales_daily_report
                 WHERE user_id = ? AND report_date BETWEEN ? AND ?
                 ORDER BY report_date DESC
                """, (rs, rowNum) -> new SalesHistorySummary(
                rs.getDate("report_date").toLocalDate(),
                rs.getInt("phone_call_count"), rs.getInt("phone_call_minutes"),
                rs.getInt("wechat_contact_count"), rs.getInt("wechat_contact_minutes"),
                rs.getInt("customer_visit_count"), rs.getInt("customer_visit_minutes"),
                rs.getInt("lead_search_count"), rs.getInt("lead_search_minutes"),
                combineRemarks(
                        remark("电话沟通", rs.getString("phone_call_remark")),
                        remark("客户微信沟通", rs.getString("wechat_contact_remark")),
                        remark("客户拜访", rs.getString("customer_visit_remark")),
                        remark("查找名单", rs.getString("lead_search_remark"))
                ),
                rs.getTimestamp("submitted_at").toLocalDateTime()
        ), user.id(), selectedStartDate, selectedEndDate);
        return Map.of(
                "startDate", selectedStartDate,
                "endDate", selectedEndDate,
                "totalCount", reports.size(),
                "reports", reports
        );
    }

    /**
     * Aggregate the salesperson's key service customers across the selected
     * period. Each customer keeps every daily conversation as a history item,
     * so repeated follow-ups are visible instead of replacing yesterday's note.
     */
    @GetMapping("/key-client-history")
    public Map<String, Object> keyClientHistory(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(defaultValue = "false") boolean includeInactive
    ) {
        AppUser user = requireSalesperson(authorization);
        LocalDate selectedEndDate = endDate == null ? LocalDate.now() : endDate;
        LocalDate selectedStartDate = startDate == null ? selectedEndDate.minusDays(29) : startDate;
        validateHistoryRange(selectedStartDate, selectedEndDate);

        List<Map<String, Object>> rows = new ArrayList<>(jdbcTemplate.queryForList("""
                SELECT report_date, key_service_customers
                  FROM sales_daily_report
                 WHERE user_id = ? AND report_date BETWEEN ? AND ?
                 ORDER BY report_date DESC
                """, user.id(), selectedStartDate, selectedEndDate));

        Map<String, Boolean> statusByCompany = new java.util.HashMap<>();
        jdbcTemplate.queryForList(
                "SELECT company_name, active FROM sales_key_customer_status WHERE user_id = ?",
                user.id()).forEach(status -> statusByCompany.put(
                String.valueOf(status.get("company_name")),
                Boolean.TRUE.equals(status.get("active"))));

        // 恢复入口不能被当前日期筛选“藏起来”：暂缓客户的历史记录即使早于筛选起始日，
        // 也要继续显示在“已暂缓跟进”区域。只追加筛选范围以外的记录，避免重复统计。
        if (includeInactive) {
            jdbcTemplate.queryForList("""
                    SELECT report_date, key_service_customers
                      FROM sales_daily_report
                     WHERE user_id = ? AND (report_date < ? OR report_date > ?)
                     ORDER BY report_date DESC
                    """, user.id(), selectedStartDate, selectedEndDate).forEach(row -> {
                Map<String, Object> historicalRow = new LinkedHashMap<>(row);
                historicalRow.put("inactiveHistoryOnly", true);
                rows.add(historicalRow);
            });
        }

        Map<String, Map<String, Object>> grouped = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            LocalDate reportDate = row.get("report_date") instanceof Date date
                    ? date.toLocalDate()
                    : LocalDate.parse(String.valueOf(row.get("report_date")));
            for (Map<String, Object> customer : readJson(String.valueOf(row.get("key_service_customers")))) {
                String companyName = text(customer.get("companyName"));
                if (companyName.isBlank()) continue;
                // 范围外追加的记录只服务于暂缓客户的历史查看，不能让活跃客户突破日期筛选。
                if (Boolean.TRUE.equals(row.get("inactiveHistoryOnly"))
                        && statusByCompany.getOrDefault(companyName, true)) continue;
                Map<String, Object> group = grouped.computeIfAbsent(companyName, key -> {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("companyName", key);
                    value.put("active", statusByCompany.getOrDefault(key, true));
                    value.put("latestDate", reportDate);
                    value.put("records", new ArrayList<Map<String, Object>>());
                    return value;
                });
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> records = (List<Map<String, Object>>) group.get("records");
                Map<String, Object> record = new LinkedHashMap<>();
                record.put("reportDate", reportDate);
                record.put("startTime", text(customer.get("startTime")));
                record.put("endTime", text(customer.get("endTime")));
                record.put("serviceContent", text(customer.get("serviceContent")));
                record.put("serviceResult", text(customer.get("serviceResult")));
                records.add(record);
            }
        }
        List<Map<String, Object>> activeCustomers = new ArrayList<>();
        List<Map<String, Object>> inactiveCustomers = new ArrayList<>();
        for (Map<String, Object> group : grouped.values()) {
            if (Boolean.TRUE.equals(group.get("active"))) activeCustomers.add(group);
            else inactiveCustomers.add(group);
        }
        return Map.of(
                "startDate", selectedStartDate,
                "endDate", selectedEndDate,
                "totalCustomers", activeCustomers.size(),
                "customers", activeCustomers,
                "inactiveCustomers", includeInactive ? inactiveCustomers : List.of()
        );
    }

    /** 标记重点客户暂缓跟进或恢复跟进；日报 JSON 历史记录始终保留。 */
    @PostMapping("/key-client-status")
    @Transactional
    public Map<String, Object> updateKeyClientStatus(
            @RequestHeader("Authorization") String authorization,
            @RequestBody KeyClientStatusRequest request
    ) {
        AppUser user = requireSalesperson(authorization);
        String companyName = clean(request.companyName());
        if (companyName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "客户名称不能为空");
        }
        jdbcTemplate.update("""
                INSERT INTO sales_key_customer_status(user_id, company_name, active, status_changed_at)
                VALUES (?, ?, ?, CURRENT_TIMESTAMP)
                ON CONFLICT (user_id, company_name) DO UPDATE SET
                    active = EXCLUDED.active, status_changed_at = CURRENT_TIMESTAMP
                """, user.id(), companyName, request.active());
        return Map.of("companyName", companyName, "active", request.active());
    }

    @GetMapping("/history/{reportDate}")
    public Map<String, Object> historyDetail(
            @RequestHeader("Authorization") String authorization,
            @org.springframework.web.bind.annotation.PathVariable LocalDate reportDate
    ) {
        AppUser user = requireSalesperson(authorization);
        List<Map<String, Object>> dailyRows = jdbcTemplate.queryForList(
                "SELECT * FROM sales_daily_report WHERE user_id = ? AND report_date = ?", user.id(), reportDate
        );
        if (dailyRows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "该日期没有已提交的日报");
        Map<String, Object> daily = dailyRows.get(0);
        List<HistoryBusiness> businesses = jdbcTemplate.query("""
                SELECT customer_name, business_type, amount, contribution_amount,
                       expected_completion_date, is_completed, change_type
                  FROM sales_business_report
                 WHERE user_id = ? AND report_date = ?
                 ORDER BY id DESC
                """, (rs, rowNum) -> new HistoryBusiness(
                rs.getString("customer_name"), rs.getString("business_type"),
                rs.getBigDecimal("amount"), rs.getBigDecimal("contribution_amount"),
                rs.getString("expected_completion_date"), rs.getBoolean("is_completed"), rs.getString("change_type")
        ), user.id(), reportDate);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reportDate", reportDate);
        result.put("workStartTime", formatTime(daily.get("work_start_time")));
        result.put("workEndTime", formatTime(daily.get("work_end_time")));
        result.put("phoneCalls", workFrom(daily, "phone_call"));
        result.put("wechatContacts", workFrom(daily, "wechat_contact"));
        result.put("customerVisits", workFrom(daily, "customer_visit"));
        result.put("leadSearches", workFrom(daily, "lead_search"));
        result.put("strengths", daily.get("strengths") == null ? "" : daily.get("strengths"));
        result.put("improvements", daily.get("improvements") == null ? "" : daily.get("improvements"));
        result.put("keyServiceCustomers", readJson(String.valueOf(daily.get("key_service_customers"))));
        result.put("businesses", businesses);
        return result;
    }

    private AppUser requireSalesperson(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.SALESPERSON) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有业务员可以提交业务员日报");
        }
        return user;
    }

    private void validate(SalesReportRequest request) {
        if (request == null || request.reportDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择日报日期");
        }
        if (request.reportDate().isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不能提交未来日期的日报");
        }
        if (request.reportDate().isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "历史日报仅支持查看，不能修改");
        }
        if (request.workStartTime() == null || request.workEndTime() == null || !request.workEndTime().isAfter(request.workStartTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "工作结束时间必须晚于开始时间");
        }
    }

    private DailyWork safeWork(DailyWork work) {
        return work == null ? new DailyWork(0, 0, "") : new DailyWork(
                Math.max(0, work.quantity()),
                Math.max(0, work.durationMinutes()),
                work.remark() == null ? "" : work.remark().trim()
        );
    }

    private void validateHistoryRange(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "开始日期不能晚于结束日期");
        }
        if (startDate.isBefore(endDate.minusDays(365))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "单次查看范围不能超过一年");
        }
    }

    private String combineRemarks(String... remarks) {
        return java.util.Arrays.stream(remarks)
                .filter(value -> !value.isBlank())
                .reduce((left, right) -> left + "；" + right)
                .orElse("");
    }

    private String remark(String label, String value) {
        return value == null || value.isBlank() ? "" : label + "：" + value;
    }

    private <T> List<T> safeList(List<T> values) {
        return values == null ? new ArrayList<>() : values;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "日报内容格式不正确");
        }
    }

    private List<Map<String, Object>> readJson(String json) {
        try {
            List<Map<String, Object>> value = objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
            return value == null ? List.of() : value;
        } catch (JacksonException exception) {
            return List.of();
        }
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private Map<String, Object> workFrom(Map<String, Object> row, String prefix) {
        return Map.of(
                "quantity", ((Number) row.get(prefix + "_count")).intValue(),
                "durationMinutes", ((Number) row.get(prefix + "_minutes")).intValue(),
                "remark", row.get(prefix + "_remark") == null ? "" : row.get(prefix + "_remark")
        );
    }

    private String formatTime(Object value) {
        if (value instanceof Time time) return time.toLocalTime().toString().substring(0, 5);
        String text = String.valueOf(value);
        return text.length() >= 5 ? text.substring(0, 5) : text;
    }

    public record SalesReportRequest(
            LocalDate reportDate,
            LocalTime workStartTime,
            LocalTime workEndTime,
            DailyWork phoneCalls,
            DailyWork wechatContacts,
            DailyWork customerVisits,
            DailyWork leadSearches,
            List<KeyServiceCustomer> keyServiceCustomers,
            String strengths,
            String improvements,
            List<ExistingBusinessInput> existingBusinesses,
            List<BusinessRecordService.BusinessInput> newBusinesses
    ) {}

    public record DailyWork(int quantity, int durationMinutes, String remark) {}

    public record KeyClientStatusRequest(String companyName, boolean active) {}

    public record KeyServiceCustomer(
            String companyName,
            String startTime,
            String endTime,
            String serviceContent,
            String serviceResult
    ) {}

    public record ExistingBusinessInput(String businessKey, BusinessRecordService.BusinessInput business) {}

    public record SalesHistorySummary(
            LocalDate reportDate,
            int phoneCallCount,
            int phoneCallMinutes,
            int wechatContactCount,
            int wechatContactMinutes,
            int customerVisitCount,
            int customerVisitMinutes,
            int leadSearchCount,
            int leadSearchMinutes,
            String combinedRemark,
            java.time.LocalDateTime submittedAt
    ) {}

    public record HistoryBusiness(
            String customerName,
            String businessType,
            BigDecimal amount,
            BigDecimal contributionAmount,
            String expectedCompletionDate,
            boolean completed,
            String changeType
    ) {}

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

}
