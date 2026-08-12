package com.example.backed.sales;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import java.math.BigDecimal;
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
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', NOW())
                ON DUPLICATE KEY UPDATE
                    work_start_time = VALUES(work_start_time), work_end_time = VALUES(work_end_time),
                    phone_call_count = VALUES(phone_call_count), phone_call_minutes = VALUES(phone_call_minutes), phone_call_remark = VALUES(phone_call_remark),
                    wechat_contact_count = VALUES(wechat_contact_count), wechat_contact_minutes = VALUES(wechat_contact_minutes), wechat_contact_remark = VALUES(wechat_contact_remark),
                    customer_visit_count = VALUES(customer_visit_count), customer_visit_minutes = VALUES(customer_visit_minutes), customer_visit_remark = VALUES(customer_visit_remark),
                    lead_search_count = VALUES(lead_search_count), lead_search_minutes = VALUES(lead_search_minutes), lead_search_remark = VALUES(lead_search_remark),
                    strengths = VALUES(strengths), improvements = VALUES(improvements),
                    key_service_customers = VALUES(key_service_customers), status = 'SUBMITTED', submitted_at = NOW()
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

    private Object readJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
        } catch (JacksonException exception) {
            return List.of();
        }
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

    public record KeyServiceCustomer(
            String companyName,
            String startTime,
            String endTime,
            String serviceContent,
            String serviceResult
    ) {}

    public record ExistingBusinessInput(String businessKey, BusinessRecordService.BusinessInput business) {}

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

}
