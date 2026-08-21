package com.example.backed.dashboard;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;

    public DashboardController(JdbcTemplate jdbcTemplate, AuthService authService) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
    }

    @GetMapping("/sales-overview")
    public SalesOverview salesOverview(@RequestHeader("Authorization") String authorization) {
        AppUser user = authService.requireUser(authorization);
        return new SalesOverview(summary(user), stackedBar(), monthlyLine());
    }

    private Summary summary(AppUser user) {
        Integer todayReportCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sales_daily_report WHERE report_date = CURRENT_DATE",
                Integer.class
        );
        Integer monthReportCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sales_daily_report WHERE report_date >= DATE_TRUNC('month', CURRENT_DATE)::date AND report_date <= CURRENT_DATE",
                Integer.class
        );
        Integer activeSalespeople = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE role_code = 'SALESPERSON' AND status = 1",
                Integer.class
        );
        Integer myTodaySubmitted = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sales_daily_report WHERE user_id = ? AND report_date = CURRENT_DATE",
                Integer.class,
                user.id()
        );
        Integer myMonthReports = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sales_daily_report WHERE user_id = ? AND report_date >= DATE_TRUNC('month', CURRENT_DATE)::date AND report_date <= CURRENT_DATE",
                Integer.class,
                user.id()
        );
        Integer myYesterdayRank = jdbcTemplate.queryForObject("""
                SELECT CASE WHEN mine.phone_call_count IS NULL THEN 0 ELSE (
                    SELECT COUNT(*) + 1 FROM sales_daily_report other
                    WHERE other.report_date = CURRENT_DATE - INTERVAL '1 day'
                      AND other.phone_call_count > mine.phone_call_count
                ) END
                FROM (SELECT ? AS user_id) cu
                LEFT JOIN sales_daily_report mine
                  ON mine.user_id = cu.user_id
                 AND mine.report_date = CURRENT_DATE - INTERVAL '1 day'
                """, Integer.class, user.id());

        return new Summary(
                value(todayReportCount),
                value(monthReportCount),
                value(activeSalespeople),
                value(myTodaySubmitted) > 0,
                value(myMonthReports),
                value(myYesterdayRank)
        );
    }

    private StackedBar stackedBar() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT u.display_name,
                       r.phone_call_count,
                       r.wechat_contact_count,
                       r.customer_visit_count,
                       r.lead_search_count
                FROM sales_daily_report r
                JOIN sys_user u ON u.id = r.user_id
                WHERE r.report_date = CURRENT_DATE - INTERVAL '1 day'
                ORDER BY r.phone_call_count DESC
                LIMIT 5
                """);

        List<String> names = new ArrayList<>();
        List<Integer> phoneCalls = new ArrayList<>();
        List<Integer> wechatContacts = new ArrayList<>();
        List<Integer> customerVisits = new ArrayList<>();
        List<Integer> leadSearches = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            names.add(String.valueOf(row.get("display_name")));
            phoneCalls.add(number(row.get("phone_call_count")));
            wechatContacts.add(number(row.get("wechat_contact_count")));
            customerVisits.add(number(row.get("customer_visit_count")));
            leadSearches.add(number(row.get("lead_search_count")));
        }
        return new StackedBar(names, phoneCalls, wechatContacts, customerVisits, leadSearches);
    }

    private MonthlyLine monthlyLine() {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);
        List<Map<String, Object>> topUsers = jdbcTemplate.queryForList("""
                SELECT current_record.user_id, u.display_name, SUM(current_record.amount) AS total_amount
                  FROM sales_business_report current_record
                  JOIN sys_user u ON u.id = current_record.user_id
                  LEFT JOIN sales_business_report newer
                    ON newer.business_key = current_record.business_key
                   AND newer.version_no > current_record.version_no
                 WHERE newer.id IS NULL
                   AND current_record.is_completed = 0
                 GROUP BY current_record.user_id, u.display_name
                 ORDER BY total_amount DESC
                LIMIT 5
                """);

        List<String> dates = monthStart.datesUntil(today.plusDays(1))
                .map(date -> date.format(DateTimeFormatter.ofPattern("MM/dd")))
                .toList();
        List<LineSeries> series = new ArrayList<>();

        for (Map<String, Object> topUser : topUsers) {
            Long userId = ((Number) topUser.get("user_id")).longValue();
            List<BigDecimal> values = new ArrayList<>();
            for (LocalDate date = monthStart; !date.isAfter(today); date = date.plusDays(1)) {
                BigDecimal dailyTotal = jdbcTemplate.queryForObject("""
                        SELECT COALESCE(SUM(version.amount), 0)
                          FROM sales_business_report version
                         WHERE version.user_id = ?
                           AND version.report_date <= ?
                           AND version.is_completed = 0
                           AND NOT EXISTS (
                               SELECT 1 FROM sales_business_report newer
                                WHERE newer.business_key = version.business_key
                                  AND newer.report_date <= ?
                                  AND newer.version_no > version.version_no
                           )
                        """, BigDecimal.class, userId, date, date);
                values.add(dailyTotal == null ? BigDecimal.ZERO : dailyTotal);
            }
            series.add(new LineSeries(String.valueOf(topUser.get("display_name")), values));
        }
        return new MonthlyLine(dates, series);
    }

    private int number(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private int value(Integer value) {
        return value == null ? 0 : value;
    }

    public record SalesOverview(Summary summary, StackedBar stackedBar, MonthlyLine monthlyLine) {}

    public record Summary(
            int todayReportCount,
            int monthReportCount,
            int activeSalespeople,
            boolean myTodaySubmitted,
            int myMonthReports,
            int myYesterdayPhoneRank
    ) {}

    public record StackedBar(
            List<String> names,
            List<Integer> phoneCalls,
            List<Integer> wechatContacts,
            List<Integer> customerVisits,
            List<Integer> leadSearches
    ) {}

    public record MonthlyLine(List<String> dates, List<LineSeries> series) {}

    public record LineSeries(String name, List<BigDecimal> values) {}
}
