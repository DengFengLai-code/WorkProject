package com.example.backed;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.backed.auth.AuthService;
import com.example.backed.admin.DepartmentManagementController;
import com.example.backed.admin.EmployeeManagementController;
import com.example.backed.manager.DepartmentEmployeeController;
import com.example.backed.manager.ManagerReportController;
import com.example.backed.reports.ReportReviewController;
import com.example.backed.sales.BusinessRecordService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class BackedApplicationTests {

    private final BusinessRecordService businessRecordService;
    private final JdbcTemplate jdbcTemplate;
    private final ManagerReportController managerReportController;
    private final ReportReviewController reportReviewController;
    private final AuthService authService;
    private final EmployeeManagementController employeeManagementController;
    private final DepartmentManagementController departmentManagementController;
    private final DepartmentEmployeeController departmentEmployeeController;

    @Autowired
    BackedApplicationTests(
            BusinessRecordService businessRecordService,
            JdbcTemplate jdbcTemplate,
            ManagerReportController managerReportController,
            ReportReviewController reportReviewController,
            AuthService authService,
            EmployeeManagementController employeeManagementController,
            DepartmentManagementController departmentManagementController,
            DepartmentEmployeeController departmentEmployeeController
    ) {
        this.businessRecordService = businessRecordService;
        this.jdbcTemplate = jdbcTemplate;
        this.managerReportController = managerReportController;
        this.reportReviewController = reportReviewController;
        this.authService = authService;
        this.employeeManagementController = employeeManagementController;
        this.departmentManagementController = departmentManagementController;
        this.departmentEmployeeController = departmentEmployeeController;
    }

    @Test
    void contextLoads() {
    }

    @Test
    @Transactional
    void secondBusinessEditOnSameDateUpdatesTodaysVersion() {
        Long userId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username = '袁世界'", Long.class);
        LocalDate reportDate = LocalDate.now();
        BusinessRecordService.BusinessRecord original = businessRecordService.appendNew(
                userId,
                reportDate.minusDays(1),
                business("同日修改测试客户", new BigDecimal("1000.00"))
        );

        assertThat(businessRecordService.saveUpdate(
                userId, reportDate, original.businessKey(), business("同日修改测试客户", new BigDecimal("1200.00"))
        )).isEqualTo(BusinessRecordService.UpdateResult.INSERTED_VERSION);

        Integer afterFirstEdit = versionCount(original.businessKey());
        assertThat(businessRecordService.saveUpdate(
                userId, reportDate, original.businessKey(), business("同日修改测试客户", new BigDecimal("1500.00"))
        )).isEqualTo(BusinessRecordService.UpdateResult.UPDATED_TODAY);

        assertThat(versionCount(original.businessKey())).isEqualTo(afterFirstEdit).isEqualTo(2);
        BusinessRecordService.BusinessRecord latest = businessRecordService.listLatest(userId, "OPEN").stream()
                .filter(record -> record.businessKey().equals(original.businessKey()))
                .findFirst()
                .orElseThrow();
        assertThat(latest.versionNo()).isEqualTo(2);
        assertThat(latest.amount()).isEqualByComparingTo("1500.00");
    }

    @Test
    @Transactional
    void managerCanSubmitAndUpdateOneReportPerDate() {
        String authorization = "Bearer " + authService.authenticate("曹文彬", "123456").token();
        LocalDate reportDate = LocalDate.now();

        managerReportController.submit(authorization, managerReport(reportDate, 26));
        managerReportController.submit(authorization, managerReport(reportDate, 30));

        Long managerId = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username = '曹文彬'", Long.class);
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM manager_daily_report WHERE user_id = ? AND report_date = ?",
                Integer.class,
                managerId,
                reportDate
        );
        Map<String, Object> loaded = managerReportController.get(authorization, reportDate);
        @SuppressWarnings("unchecked")
        Map<String, Object> phoneCalls = (Map<String, Object>) loaded.get("phoneCalls");

        assertThat(count).isEqualTo(1);
        assertThat(phoneCalls.get("quantity")).isEqualTo(30);
        assertThat((List<?>) loaded.get("keyServiceCustomers")).hasSize(1);
        assertThat((List<?>) loaded.get("teamWorkItems")).hasSize(1);
    }

    @Test
    @Transactional
    void generalManagerCanFilterReportsAndReadFiveDayCombinedRemarks() {
        jdbcTemplate.update("""
                INSERT INTO sys_user(username, password_hash, display_name, role_code)
                VALUES ('review_test_sales', 'test', '日报查看测试员', 'SALESPERSON')
                """);
        Long testUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = 'review_test_sales'", Long.class
        );
        LocalDate reportDate = LocalDate.of(2026, 7, 15);
        jdbcTemplate.update("""
                INSERT INTO sales_daily_report(
                    user_id, report_date, work_start_time, work_end_time,
                    phone_call_count, phone_call_minutes, phone_call_remark,
                    wechat_contact_count, wechat_contact_minutes,
                    customer_visit_count, customer_visit_minutes,
                    lead_search_count, lead_search_minutes, lead_search_remark,
                    key_service_customers
                ) VALUES (?, ?, '09:00:00', '18:00:00', 20, 60, '111', 8, 30, 2, 20, 6, 25, '222', CAST(? AS jsonb))
                """, testUserId, reportDate, """
                [{"companyName":"测试重点客户","startTime":"10:00","endTime":"11:00","serviceContent":"沟通高企申报","serviceResult":"下周继续跟进"}]
                """);
        String authorization = "Bearer " + authService.authenticate("李永", "123456").token();

        Map<String, Object> list = reportReviewController.list(
                authorization, reportDate, "SALESPERSON", "日报查看测试"
        );
        Map<String, Object> history = reportReviewController.history(authorization, testUserId, reportDate);
        Map<String, Object> keyClients = reportReviewController.keyClients(authorization, testUserId, reportDate);

        @SuppressWarnings("unchecked")
        List<ReportReviewController.ReportSummary> summaries =
                (List<ReportReviewController.ReportSummary>) list.get("reports");
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0).phoneCallCount()).isEqualTo(20);
        assertThat(summaries.get(0).phoneCallMinutes()).isEqualTo(60);
        assertThat(summaries.get(0).leadSearchCount()).isEqualTo(6);
        assertThat(summaries.get(0).leadSearchMinutes()).isEqualTo(25);
        assertThat(summaries.get(0).combinedRemark()).isEqualTo("电话沟通：111；查找名单：222");
        assertThat(list.get("submittedCount")).isEqualTo(1L);
        @SuppressWarnings("unchecked")
        List<ReportReviewController.HistoryDay> days = (List<ReportReviewController.HistoryDay>) history.get("days");
        assertThat(days).hasSize(5);
        assertThat(days.get(0).submitted()).isTrue();
        assertThat(days.get(0).phoneCallCount()).isEqualTo(20);
        assertThat(days.get(0).combinedRemark()).isEqualTo("电话沟通：111；查找名单：222");
        assertThat(days.get(1).submitted()).isFalse();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> customers = (List<Map<String, Object>>) keyClients.get("customers");
        assertThat(customers).hasSize(1);
        assertThat(customers.get(0).get("companyName")).isEqualTo("测试重点客户");
    }

    @Test
    @Transactional
    void departmentPermissionsAndRealNameAccountsWork() {
        String managerAuthorization = "Bearer " + authService.authenticate("曹文彬", "123456").token();
        Map<String, Object> departmentEmployees = departmentEmployeeController.list(managerAuthorization);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> employees = (List<Map<String, Object>>) departmentEmployees.get("employees");

        assertThat(departmentEmployees.get("departmentName")).isEqualTo("三部");
        assertThat(employees).extracting(row -> row.get("displayName"))
                .containsExactlyInAnyOrder("夏鑫明", "姜维维", "朱晨阳", "李泽宇", "袁世界");

        String generalManagerAuthorization = "Bearer " + authService.authenticate("李永", "123456").token();
        Map<String, Object> listed = employeeManagementController.list(generalManagerAuthorization);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> activeEmployees = (List<Map<String, Object>>) listed.get("activeEmployees");
        assertThat(activeEmployees).hasSize(11);

        Long thirdDepartmentId = jdbcTemplate.queryForObject(
                "SELECT id FROM department WHERE name = '三部'", Long.class
        );
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> departmentManagementController.delete(generalManagerAuthorization, thirdDepartmentId)
        ).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("还有 6 名在职员工");
    }

    private Integer versionCount(String businessKey) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sales_business_report WHERE business_key = ?",
                Integer.class,
                businessKey
        );
    }

    private BusinessRecordService.BusinessInput business(String customerName, BigDecimal amount) {
        return new BusinessRecordService.BusinessInput(
                customerName, "测试业务", "1000元/项", amount, new BigDecimal("500.00"), "预计月底"
        );
    }

    private ManagerReportController.ManagerReportRequest managerReport(LocalDate reportDate, int phoneCount) {
        return new ManagerReportController.ManagerReportRequest(
                reportDate,
                LocalTime.of(9, 0),
                LocalTime.of(17, 50),
                new ManagerReportController.DailyWork(phoneCount, 120, ""),
                new ManagerReportController.DailyWork(11, 300, ""),
                new ManagerReportController.DailyWork(1, 240, ""),
                List.of(new ManagerReportController.KeyServiceCustomer(
                        "对数上海电子科技有限公司", "10:00", "18:00", "合同盖章、收款", "已收款"
                )),
                List.of(new ManagerReportController.TeamWorkItem(
                        "制定目标", "17:00", "18:00", "制定本月团队目标并细分实现", "明天开会落实个人业绩"
                ))
        );
    }

}
