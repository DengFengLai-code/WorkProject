package com.example.backed.config;

import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DemoDataInitializer implements CommandLineRunner {

    private static final String STAFF_MIGRATION = "real-staff-20260810-v1";
    private static final List<SeedStaff> REAL_STAFF = List.of(
            new SeedStaff("曹文彬", "曹文彬", "MANAGER", "经理", "三部"),
            new SeedStaff("袁世景", "袁世景", "SALESPERSON", "销售", "三部"),
            new SeedStaff("姜维维", "姜维维", "SALESPERSON", "销售", "三部"),
            new SeedStaff("李泽宇", "李泽宇", "SALESPERSON", "销售", "三部"),
            new SeedStaff("朱晨阳", "朱晨阳", "SALESPERSON", "销售", "三部"),
            new SeedStaff("夏鑫明", "夏鑫明", "SALESPERSON", "销售", "三部"),
            new SeedStaff("李永", "李永", "GENERAL_MANAGER", "总经理", null),
            new SeedStaff("肖汇伟", "肖汇伟", "SALESPERSON", "销售", "一部"),
            new SeedStaff("戴奕新", "戴奕新", "SALESPERSON", "销售", "一部"),
            new SeedStaff("邱礼君", "邱礼君", "SALESPERSON", "销售", "一部"),
            new SeedStaff("伍笔予", "伍笔予", "SALESPERSON", "销售", "一部")
    );

    private final JdbcTemplate jdbcTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DemoDataInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void run(String... args) {
        ensureBusinessUpdatedAtColumn();
        ensureSalesEvaluationColumns();
        ensureUserManagementSchema();
        if (migrationApplied()) return;

        Long firstDepartment = ensureDepartment("一部");
        Long thirdDepartment = ensureDepartment("三部");
        archiveLegacyAccounts();
        for (SeedStaff staff : REAL_STAFF) {
            Long departmentId = "一部".equals(staff.department()) ? firstDepartment
                    : "三部".equals(staff.department()) ? thirdDepartment : null;
            upsertRealStaff(staff, departmentId);
        }
        jdbcTemplate.update("INSERT INTO app_data_migration(migration_key) VALUES (?)", STAFF_MIGRATION);
    }

    private void ensureUserManagementSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS department (
                    id BIGINT PRIMARY KEY AUTO_INCREMENT,
                    name VARCHAR(64) NOT NULL,
                    status TINYINT NOT NULL DEFAULT 1,
                    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    UNIQUE KEY uk_department_name (name),
                    KEY idx_department_status (status)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS app_data_migration (
                    migration_key VARCHAR(100) PRIMARY KEY,
                    applied_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """);
        addUserColumnIfMissing("position_name", "VARCHAR(64) NOT NULL DEFAULT '销售' AFTER role_code");
        addUserColumnIfMissing("department_id", "BIGINT NULL AFTER position_name");
        addUserColumnIfMissing("departed_at", "DATETIME NULL AFTER status");
        jdbcTemplate.update("""
                UPDATE sys_user
                   SET position_name = CASE role_code
                       WHEN 'GENERAL_MANAGER' THEN '总经理'
                       WHEN 'MANAGER' THEN '经理'
                       ELSE '销售' END
                 WHERE position_name IS NULL OR position_name = ''
                """);
    }

    private void addUserColumnIfMissing(String columnName, String definition) {
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = ?",
                Integer.class, columnName
        );
        if (exists != null && exists == 0) {
            jdbcTemplate.execute("ALTER TABLE sys_user ADD COLUMN " + columnName + " " + definition);
        }
    }

    private boolean migrationApplied() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_data_migration WHERE migration_key = ?",
                Integer.class, STAFF_MIGRATION
        );
        return count != null && count > 0;
    }

    private Long ensureDepartment(String name) {
        jdbcTemplate.update("""
                INSERT INTO department(name, status) VALUES (?, 1)
                ON DUPLICATE KEY UPDATE status = 1
                """, name);
        return jdbcTemplate.queryForObject("SELECT id FROM department WHERE name = ?", Long.class, name);
    }

    private void archiveLegacyAccounts() {
        String placeholders = String.join(",", REAL_STAFF.stream().map(staff -> "?").toList());
        Object[] names = REAL_STAFF.stream().map(SeedStaff::username).toArray();
        jdbcTemplate.update(
                "UPDATE sys_user SET status = 2 WHERE username NOT IN (" + placeholders + ")",
                names
        );
    }

    private void upsertRealStaff(SeedStaff staff, Long departmentId) {
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = ?", Integer.class, staff.username()
        );
        String passwordHash = passwordEncoder.encode("123456");
        if (exists != null && exists > 0) {
            jdbcTemplate.update("""
                    UPDATE sys_user
                       SET password_hash = ?, display_name = ?, role_code = ?, position_name = ?,
                           department_id = ?, status = 1, departed_at = NULL
                     WHERE username = ?
                    """, passwordHash, staff.displayName(), staff.role(), staff.positionName(),
                    departmentId, staff.username());
            return;
        }
        jdbcTemplate.update("""
                INSERT INTO sys_user(
                    username, password_hash, display_name, role_code,
                    position_name, department_id, status
                ) VALUES (?, ?, ?, ?, ?, ?, 1)
                """, staff.username(), passwordHash, staff.displayName(), staff.role(),
                staff.positionName(), departmentId);
    }

    private void ensureBusinessUpdatedAtColumn() {
        Integer exists = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                  FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 'sales_business_report'
                   AND COLUMN_NAME = 'updated_at'
                """, Integer.class);
        if (exists != null && exists == 0) {
            jdbcTemplate.execute("""
                    ALTER TABLE sales_business_report
                    ADD COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
                    ON UPDATE CURRENT_TIMESTAMP AFTER created_at
                    """);
        }
    }

    private void ensureSalesEvaluationColumns() {
        addSalesColumnIfMissing("strengths", "VARCHAR(1000) NULL AFTER lead_search_remark");
        addSalesColumnIfMissing("improvements", "VARCHAR(1000) NULL AFTER strengths");
    }

    private void addSalesColumnIfMissing(String columnName, String definition) {
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sales_daily_report' AND COLUMN_NAME = ?",
                Integer.class, columnName
        );
        if (exists != null && exists == 0) {
            jdbcTemplate.execute("ALTER TABLE sales_daily_report ADD COLUMN " + columnName + " " + definition);
        }
    }

    private record SeedStaff(
            String username,
            String displayName,
            String role,
            String positionName,
            String department
    ) {}
}
