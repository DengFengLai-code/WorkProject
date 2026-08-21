package com.example.backed.business;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import com.example.backed.sales.BusinessRecordService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Time-bounded business overview filtered by the project creation date.
 * Salespeople only see their own projects; managers only see active salespeople in their department;
 * the general manager can see every active salesperson.
 */
@RestController
@RequestMapping({"/api/general-manager/business", "/api/manager/business", "/api/sales/business-overview"})
public class BusinessOverviewController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;
    private final BusinessRecordService businessService;

    public BusinessOverviewController(JdbcTemplate jdbcTemplate, AuthService authService, BusinessRecordService businessService) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
        this.businessService = businessService;
    }

    @GetMapping
    public OverviewResponse overview(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate
    ) {
        AppUser viewer = authService.requireUser(authorization);
        DateRange range = normalizeRange(startDate, endDate);
        List<PersonSeed> visiblePeople = visiblePeople(viewer);
        List<Person> people = visiblePeople.stream().map(person -> summary(person, range)).toList();
        BigDecimal totalAmount = people.stream().map(Person::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalContribution = people.stream().map(Person::totalContribution).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new OverviewResponse(range.startDate(), range.endDate(), people,
                people.stream().mapToInt(Person::businessCount).sum(), totalAmount, totalContribution);
    }

    @GetMapping("/{userId}")
    public DetailResponse details(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate
    ) {
        AppUser viewer = authService.requireUser(authorization);
        DateRange range = normalizeRange(startDate, endDate);
        PersonSeed person = visiblePeople(viewer).stream()
                .filter(candidate -> candidate.userId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "无权查看该员工的业务情况"));
        return new DetailResponse(person.displayName(), person.roleName(), range.startDate(), range.endDate(),
                businessService.listLatest(userId, "ALL", range.startDate(), range.endDate()));
    }

    private Person summary(PersonSeed person, DateRange range) {
        List<BusinessRecordService.BusinessRecord> records = businessService.listLatest(
                person.userId(), "ALL", range.startDate(), range.endDate());
        BigDecimal amount = records.stream().map(BusinessRecordService.BusinessRecord::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal contribution = records.stream().map(BusinessRecordService.BusinessRecord::contributionAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int completed = (int) records.stream().filter(BusinessRecordService.BusinessRecord::completed).count();
        return new Person(person.userId(), person.displayName(), person.role(), person.roleName(),
                records.size(), completed, records.size() - completed, amount, contribution);
    }

    private List<PersonSeed> visiblePeople(AppUser viewer) {
        if (viewer.role() == UserRole.SALESPERSON) {
            return List.of(new PersonSeed(viewer.id(), viewer.displayName(), UserRole.SALESPERSON,
                    UserRole.SALESPERSON.getDisplayName()));
        }

        String sql = "SELECT id, display_name, role_code FROM sys_user "
                + "WHERE status = 1 AND role_code = 'SALESPERSON' ";
        Object[] parameters = new Object[]{};
        if (viewer.role() == UserRole.MANAGER) {
            Long departmentId = jdbcTemplate.query(
                    "SELECT department_id FROM sys_user WHERE id = ? AND status = 1",
                    (rs, rowNum) -> rs.getObject("department_id", Long.class), viewer.id()
            ).stream().findFirst().orElse(null);
            if (departmentId == null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "当前经理尚未分配所属部门");
            }
            sql += "AND department_id = ? ";
            parameters = new Object[]{departmentId};
        } else if (viewer.role() != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "无权查看业务情况");
        }
        sql += "ORDER BY display_name";
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            UserRole role = UserRole.valueOf(rs.getString("role_code"));
            return new PersonSeed(rs.getLong("id"), rs.getString("display_name"), role, role.getDisplayName());
        }, parameters);
    }

    private DateRange normalizeRange(LocalDate startDate, LocalDate endDate) {
        LocalDate selectedEndDate = endDate == null ? LocalDate.now() : endDate;
        LocalDate selectedStartDate = startDate == null ? selectedEndDate.minusDays(29) : startDate;
        if (selectedStartDate.isAfter(selectedEndDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "开始日期不能晚于结束日期");
        }
        if (selectedStartDate.isBefore(selectedEndDate.minusYears(5))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "业务查询时间范围不能超过五年");
        }
        return new DateRange(selectedStartDate, selectedEndDate);
    }

    private record DateRange(LocalDate startDate, LocalDate endDate) {}
    private record PersonSeed(Long userId, String displayName, UserRole role, String roleName) {}

    public record OverviewResponse(LocalDate startDate, LocalDate endDate, List<Person> people,
                                   int businessCount, BigDecimal totalAmount, BigDecimal totalContribution) {}

    public record Person(Long userId, String displayName, UserRole role, String roleName,
                         int businessCount, int completedCount, int openCount,
                         BigDecimal totalAmount, BigDecimal totalContribution) {}

    public record DetailResponse(String displayName, String roleName, LocalDate startDate, LocalDate endDate,
                                 List<BusinessRecordService.BusinessRecord> records) {}
}
