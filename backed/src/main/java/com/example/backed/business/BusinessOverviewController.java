package com.example.backed.business;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import com.example.backed.sales.BusinessRecordService;
import java.math.BigDecimal;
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

@RestController
@RequestMapping("/api/general-manager/business")
public class BusinessOverviewController {

    private final JdbcTemplate jdbcTemplate;
    private final AuthService authService;
    private final BusinessRecordService businessService;

    public BusinessOverviewController(
            JdbcTemplate jdbcTemplate,
            AuthService authService,
            BusinessRecordService businessService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.authService = authService;
        this.businessService = businessService;
    }

    @GetMapping
    public OverviewResponse overview(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(defaultValue = "ALL") String role
    ) {
        requireGeneralManager(authorization);
        String roleFilter = normalizeRole(role);
        List<Person> people = jdbcTemplate.query(
                "SELECT id, display_name, role_code FROM sys_user WHERE status = 1 "
                        + "AND role_code IN ('SALESPERSON', 'MANAGER') "
                        + ("ALL".equals(roleFilter) ? "" : "AND role_code = ? ")
                        + "ORDER BY display_name",
                (rs, rowNum) -> {
                    UserRole userRole = UserRole.valueOf(rs.getString("role_code"));
                    List<BusinessRecordService.BusinessRecord> records = businessService.listLatest(rs.getLong("id"), "ALL");
                    BigDecimal amount = records.stream().map(BusinessRecordService.BusinessRecord::amount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal contribution = records.stream().map(BusinessRecordService.BusinessRecord::contributionAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    int completed = (int) records.stream().filter(BusinessRecordService.BusinessRecord::completed).count();
                    return new Person(
                            rs.getLong("id"), rs.getString("display_name"), userRole, userRole.getDisplayName(),
                            records.size(), completed, records.size() - completed, amount, contribution
                    );
                },
                "ALL".equals(roleFilter) ? new Object[]{} : new Object[]{roleFilter}
        );
        BigDecimal totalAmount = people.stream().map(Person::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalContribution = people.stream().map(Person::totalContribution).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new OverviewResponse(people, people.stream().mapToInt(Person::businessCount).sum(), totalAmount, totalContribution);
    }

    @GetMapping("/{userId}")
    public DetailResponse details(
            @RequestHeader("Authorization") String authorization,
            @PathVariable Long userId
    ) {
        requireGeneralManager(authorization);
        Person person = jdbcTemplate.query(
                "SELECT id, display_name, role_code FROM sys_user WHERE id = ? AND status = 1 "
                        + "AND role_code IN ('SALESPERSON', 'MANAGER')",
                (rs, rowNum) -> new Person(
                        rs.getLong("id"), rs.getString("display_name"), UserRole.valueOf(rs.getString("role_code")),
                        UserRole.valueOf(rs.getString("role_code")).getDisplayName(), 0, 0, 0,
                        BigDecimal.ZERO, BigDecimal.ZERO
                ),
                userId
        ).stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "业务人员不存在"));
        List<BusinessRecordService.BusinessRecord> records = businessService.listLatest(userId, "ALL");
        return new DetailResponse(person.displayName(), person.roleName(), records);
    }

    private String normalizeRole(String role) {
        if ("MANAGER".equalsIgnoreCase(role)) return "MANAGER";
        if ("SALESPERSON".equalsIgnoreCase(role)) return "SALESPERSON";
        return "ALL";
    }

    private void requireGeneralManager(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.GENERAL_MANAGER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有总经理可以查看总体业务");
        }
    }

    public record OverviewResponse(List<Person> people, int businessCount, BigDecimal totalAmount, BigDecimal totalContribution) {}

    public record Person(
            Long userId, String displayName, UserRole role, String roleName,
            int businessCount, int completedCount, int openCount,
            BigDecimal totalAmount, BigDecimal totalContribution
    ) {}

    public record DetailResponse(
            String displayName, String roleName, List<BusinessRecordService.BusinessRecord> records
    ) {}
}
