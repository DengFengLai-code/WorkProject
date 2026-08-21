package com.example.backed.manager;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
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
@RequestMapping("/api/manager/reports")
public class ManagerReportController {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final AuthService authService;

    public ManagerReportController(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, AuthService authService) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.authService = authService;
    }

    @PostMapping
    @Transactional
    public Map<String, Object> submit(
            @RequestHeader("Authorization") String authorization,
            @RequestBody ManagerReportRequest request
    ) {
        AppUser user = requireManager(authorization);
        validate(request);
        DailyWork phone = safeWork(request.phoneCalls());
        DailyWork wechat = safeWork(request.wechatContacts());
        DailyWork visit = safeWork(request.customerVisits());

        jdbcTemplate.update("""
                INSERT INTO manager_daily_report(
                    user_id, report_date, work_start_time, work_end_time,
                    phone_call_count, phone_call_minutes, phone_call_remark,
                    wechat_contact_count, wechat_contact_minutes, wechat_contact_remark,
                    customer_visit_count, customer_visit_minutes, customer_visit_remark,
                    key_service_customers, team_work_items, status, submitted_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), 'SUBMITTED', CURRENT_TIMESTAMP)
                ON CONFLICT (user_id, report_date) DO UPDATE SET
                    work_start_time = EXCLUDED.work_start_time, work_end_time = EXCLUDED.work_end_time,
                    phone_call_count = EXCLUDED.phone_call_count, phone_call_minutes = EXCLUDED.phone_call_minutes, phone_call_remark = EXCLUDED.phone_call_remark,
                    wechat_contact_count = EXCLUDED.wechat_contact_count, wechat_contact_minutes = EXCLUDED.wechat_contact_minutes, wechat_contact_remark = EXCLUDED.wechat_contact_remark,
                    customer_visit_count = EXCLUDED.customer_visit_count, customer_visit_minutes = EXCLUDED.customer_visit_minutes, customer_visit_remark = EXCLUDED.customer_visit_remark,
                    key_service_customers = EXCLUDED.key_service_customers, team_work_items = EXCLUDED.team_work_items,
                    status = 'SUBMITTED', submitted_at = CURRENT_TIMESTAMP
                """,
                user.id(), request.reportDate(), Time.valueOf(request.workStartTime()), Time.valueOf(request.workEndTime()),
                phone.quantity(), phone.durationMinutes(), phone.remark(),
                wechat.quantity(), wechat.durationMinutes(), wechat.remark(),
                visit.quantity(), visit.durationMinutes(), visit.remark(),
                writeJson(safeList(request.keyServiceCustomers())),
                writeJson(safeList(request.teamWorkItems()))
        );

        return Map.of(
                "message", "经理日报提交成功",
                "reportDate", request.reportDate(),
                "status", "SUBMITTED"
        );
    }

    @GetMapping
    public Map<String, Object> get(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate date
    ) {
        AppUser user = requireManager(authorization);
        LocalDate reportDate = date == null ? LocalDate.now() : date;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM manager_daily_report WHERE user_id = ? AND report_date = ?",
                user.id(), reportDate
        );
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "当天还没有提交经理日报");

        Map<String, Object> row = rows.get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reportDate", reportDate);
        result.put("workStartTime", formatTime(row.get("work_start_time")));
        result.put("workEndTime", formatTime(row.get("work_end_time")));
        result.put("phoneCalls", workFrom(row, "phone_call"));
        result.put("wechatContacts", workFrom(row, "wechat_contact"));
        result.put("customerVisits", workFrom(row, "customer_visit"));
        result.put("keyServiceCustomers", readJson(String.valueOf(row.get("key_service_customers"))));
        result.put("teamWorkItems", readJson(String.valueOf(row.get("team_work_items"))));
        return result;
    }

    private AppUser requireManager(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有经理可以提交经理日报");
        }
        return user;
    }

    private void validate(ManagerReportRequest request) {
        if (request == null || request.reportDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择日报日期");
        }
        if (request.reportDate().isAfter(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不能提交未来日期的日报");
        }
        if (request.workStartTime() == null || request.workEndTime() == null
                || !request.workEndTime().isAfter(request.workStartTime())) {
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
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "经理日报内容格式不正确");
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

    public record ManagerReportRequest(
            LocalDate reportDate,
            LocalTime workStartTime,
            LocalTime workEndTime,
            DailyWork phoneCalls,
            DailyWork wechatContacts,
            DailyWork customerVisits,
            List<KeyServiceCustomer> keyServiceCustomers,
            List<TeamWorkItem> teamWorkItems
    ) {}

    public record DailyWork(int quantity, int durationMinutes, String remark) {}

    public record KeyServiceCustomer(
            String companyName,
            String startTime,
            String endTime,
            String serviceContent,
            String serviceResult
    ) {}

    public record TeamWorkItem(
            String teamWork,
            String startTime,
            String endTime,
            String workContent,
            String workResult
    ) {}
}
