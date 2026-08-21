package com.example.backed.sales;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BusinessRecordService {

    private static final String LATEST_BUSINESS_SQL = """
            SELECT current_record.*
              FROM sales_business_report current_record
              LEFT JOIN sales_business_report newer
                ON newer.business_key = current_record.business_key
               AND (newer.version_no > current_record.version_no
                    OR (newer.version_no = current_record.version_no AND newer.id > current_record.id))
             WHERE newer.id IS NULL
               AND current_record.user_id = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public BusinessRecordService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<BusinessRecord> listLatest(Long userId, String status) {
        return listLatest(userId, status, null, null);
    }

    /** Returns the latest version of each project created within the selected date range. */
    public List<BusinessRecord> listLatest(Long userId, String status, LocalDate startDate, LocalDate endDate) {
        String statusSql = switch (status == null ? "ALL" : status.toUpperCase()) {
            case "OPEN" -> " AND current_record.is_completed = 0";
            case "COMPLETED" -> " AND current_record.is_completed = 1";
            default -> "";
        };
        String dateSql = startDate == null || endDate == null ? "" : """
                 AND EXISTS (
                    SELECT 1 FROM sales_business_report initial_record
                     WHERE initial_record.business_key = current_record.business_key
                       AND initial_record.version_no = 1
                       AND initial_record.report_date BETWEEN ? AND ?
                 )
                """;
        List<Object> parameters = new java.util.ArrayList<>();
        parameters.add(userId);
        if (!dateSql.isEmpty()) {
            parameters.add(startDate);
            parameters.add(endDate);
        }
        return jdbcTemplate.query(
                LATEST_BUSINESS_SQL + statusSql + dateSql + " ORDER BY current_record.report_date DESC, current_record.id DESC",
                (rs, rowNum) -> new BusinessRecord(
                        rs.getLong("id"),
                        rs.getString("business_key"),
                        rs.getLong("user_id"),
                        rs.getDate("report_date").toLocalDate(),
                        rs.getInt("version_no"),
                        rs.getString("customer_name"),
                        rs.getString("business_type"),
                        rs.getString("unit_price"),
                        rs.getBigDecimal("amount"),
                        rs.getBigDecimal("contribution_amount"),
                        rs.getString("expected_completion_date"),
                        rs.getBoolean("is_completed"),
                        rs.getString("change_type")
                ),
                parameters.toArray()
        );
    }

    public BusinessRecord appendNew(Long userId, LocalDate reportDate, BusinessInput input) {
        validate(input);
        String businessKey = UUID.randomUUID().toString();
        jdbcTemplate.update("""
                INSERT INTO sales_business_report(
                    business_key, user_id, report_date, version_no, previous_version_id, change_type,
                    customer_name, business_type, unit_price, amount, contribution_amount,
                    expected_completion_date, is_completed
                ) VALUES (?, ?, ?, 1, NULL, 'NEW', ?, ?, ?, ?, ?, ?, 0)
                """,
                businessKey, userId, reportDate,
                clean(input.customerName()), clean(input.businessType()), clean(input.unitPrice()),
                money(input.amount()), money(input.contributionAmount()), clean(input.expectedCompletionDate())
        );
        return latestByKey(userId, businessKey);
    }

    public UpdateResult saveUpdate(Long userId, LocalDate reportDate, String businessKey, BusinessInput input) {
        validate(input);
        BusinessRecord latest = latestByKey(userId, businessKey);
        if (latest.completed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已完结业务不能在日报中修改");
        }
        if (sameContent(latest, input)) return UpdateResult.UNCHANGED;

        if (latest.reportDate().equals(reportDate) && "UPDATE".equals(latest.changeType())) {
            jdbcTemplate.update("""
                    UPDATE sales_business_report
                       SET customer_name = ?, business_type = ?, unit_price = ?, amount = ?,
                           contribution_amount = ?, expected_completion_date = ?
                     WHERE id = ? AND user_id = ?
                    """,
                    clean(input.customerName()), clean(input.businessType()), clean(input.unitPrice()),
                    money(input.amount()), money(input.contributionAmount()), clean(input.expectedCompletionDate()),
                    latest.id(), userId
            );
            return UpdateResult.UPDATED_TODAY;
        }

        insertVersion(latest, reportDate, input, false, "UPDATE");
        return UpdateResult.INSERTED_VERSION;
    }

    public BusinessRecord appendCompletion(Long userId, String businessKey, boolean completed) {
        BusinessRecord latest = latestByKey(userId, businessKey);
        if (latest.completed() == completed) return latest;
        BusinessInput input = new BusinessInput(
                latest.customerName(), latest.businessType(), latest.unitPrice(), latest.amount(),
                latest.contributionAmount(), latest.expectedCompletionDate()
        );
        insertVersion(latest, LocalDate.now(), input, completed, completed ? "COMPLETE" : "REOPEN");
        return latestByKey(userId, businessKey);
    }

    /**
     * 删除业务的全部历史版本。
     *
     * 业务采用版本化保存，因此删除时要按 business_key 一次清理该业务的所有版本，
     * 否则旧版本仍会在后续查询中重新显示。日报表本身不受影响。
     */
    public void deleteBusiness(Long userId, String businessKey) {
        if (businessKey == null || businessKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "业务标识不能为空");
        }
        int deleted = jdbcTemplate.update("""
                DELETE FROM sales_business_report
                 WHERE user_id = ? AND business_key = ?
                """, userId, businessKey.trim());
        if (deleted == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "业务不存在或无权删除");
        }
    }

    private void insertVersion(BusinessRecord latest, LocalDate reportDate, BusinessInput input, boolean completed, String changeType) {
        jdbcTemplate.update("""
                INSERT INTO sales_business_report(
                    business_key, user_id, report_date, version_no, previous_version_id, change_type,
                    customer_name, business_type, unit_price, amount, contribution_amount,
                    expected_completion_date, is_completed
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                latest.businessKey(), latest.userId(), reportDate, latest.versionNo() + 1, latest.id(), changeType,
                clean(input.customerName()), clean(input.businessType()), clean(input.unitPrice()),
                money(input.amount()), money(input.contributionAmount()), clean(input.expectedCompletionDate()),
                completed ? 1 : 0
        );
    }

    private BusinessRecord latestByKey(Long userId, String businessKey) {
        List<BusinessRecord> records = jdbcTemplate.query("""
                SELECT * FROM sales_business_report
                 WHERE user_id = ? AND business_key = ?
                 ORDER BY version_no DESC, id DESC
                 LIMIT 1
                """,
                (rs, rowNum) -> new BusinessRecord(
                        rs.getLong("id"), rs.getString("business_key"), rs.getLong("user_id"),
                        rs.getDate("report_date").toLocalDate(), rs.getInt("version_no"),
                        rs.getString("customer_name"), rs.getString("business_type"), rs.getString("unit_price"),
                        rs.getBigDecimal("amount"), rs.getBigDecimal("contribution_amount"),
                        rs.getString("expected_completion_date"), rs.getBoolean("is_completed"), rs.getString("change_type")
                ),
                userId, businessKey
        );
        if (records.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "业务不存在");
        return records.get(0);
    }

    private boolean sameContent(BusinessRecord latest, BusinessInput input) {
        return Objects.equals(clean(latest.customerName()), clean(input.customerName()))
                && Objects.equals(clean(latest.businessType()), clean(input.businessType()))
                && Objects.equals(clean(latest.unitPrice()), clean(input.unitPrice()))
                && money(latest.amount()).compareTo(money(input.amount())) == 0
                && money(latest.contributionAmount()).compareTo(money(input.contributionAmount())) == 0
                && Objects.equals(clean(latest.expectedCompletionDate()), clean(input.expectedCompletionDate()));
    }

    private void validate(BusinessInput input) {
        if (input == null || clean(input.customerName()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请填写客户名称");
        }
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public record BusinessInput(
            String customerName,
            String businessType,
            String unitPrice,
            BigDecimal amount,
            BigDecimal contributionAmount,
            String expectedCompletionDate
    ) {}

    public enum UpdateResult {
        UNCHANGED,
        INSERTED_VERSION,
        UPDATED_TODAY
    }

    public record BusinessRecord(
            Long id,
            String businessKey,
            Long userId,
            LocalDate reportDate,
            int versionNo,
            String customerName,
            String businessType,
            String unitPrice,
            BigDecimal amount,
            BigDecimal contributionAmount,
            String expectedCompletionDate,
            boolean completed,
            String changeType
    ) {}
}
