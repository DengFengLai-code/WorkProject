-- 将旧版每日 JSON 快照迁移为追加式业务版本记录。
-- 执行前应先备份 sales_business_report；此脚本针对 MySQL 5.7。

RENAME TABLE sales_business_report TO sales_business_report_legacy;
ALTER TABLE sales_business_report_legacy DROP FOREIGN KEY fk_sales_business_user;

CREATE TABLE sales_business_report (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    business_key CHAR(36) NOT NULL,
    user_id BIGINT NOT NULL,
    report_date DATE NOT NULL,
    version_no INT NOT NULL DEFAULT 1,
    previous_version_id BIGINT NULL,
    change_type VARCHAR(20) NOT NULL,
    customer_name VARCHAR(200) NOT NULL,
    business_type VARCHAR(200) NOT NULL,
    unit_price VARCHAR(200) NULL,
    amount DECIMAL(14,2) NOT NULL DEFAULT 0,
    contribution_amount DECIMAL(14,2) NOT NULL DEFAULT 0,
    expected_completion_date VARCHAR(100) NULL,
    is_completed TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_business_version (business_key, version_no),
    KEY idx_business_user_status (user_id, is_completed),
    KEY idx_business_user_date (user_id, report_date),
    KEY idx_business_previous (previous_version_id),
    CONSTRAINT fk_business_version_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_business_version_previous FOREIGN KEY (previous_version_id) REFERENCES sales_business_report (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

DELIMITER $$
CREATE PROCEDURE migrate_legacy_business()
BEGIN
    DECLARE finished INT DEFAULT 0;
    DECLARE legacy_user_id BIGINT;
    DECLARE legacy_report_date DATE;
    DECLARE legacy_json JSON;
    DECLARE item_index INT DEFAULT 0;
    DECLARE item_count INT DEFAULT 0;
    DECLARE customer_name_value VARCHAR(200);
    DECLARE business_type_value VARCHAR(200);
    DECLARE unit_price_value VARCHAR(200);
    DECLARE expected_date_value VARCHAR(100);
    DECLARE amount_value DECIMAL(14,2);
    DECLARE contribution_value DECIMAL(14,2);
    DECLARE business_key_value CHAR(36);
    DECLARE previous_id_value BIGINT;
    DECLARE version_value INT;

    DECLARE legacy_cursor CURSOR FOR
        SELECT legacy.user_id, legacy.report_date, legacy.unfinished_customers
        FROM sales_business_report_legacy legacy
        ORDER BY legacy.user_id, legacy.report_date, legacy.id;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET finished = 1;

    OPEN legacy_cursor;
    migration_loop: LOOP
        FETCH legacy_cursor INTO legacy_user_id, legacy_report_date, legacy_json;
        IF finished = 1 THEN LEAVE migration_loop; END IF;
        SET item_index = 0;
        SET item_count = JSON_LENGTH(legacy_json);
        WHILE item_index < item_count DO
            SET customer_name_value = JSON_UNQUOTE(JSON_EXTRACT(legacy_json, CONCAT('$[', item_index, '].customerName')));
            SET business_type_value = JSON_UNQUOTE(JSON_EXTRACT(legacy_json, CONCAT('$[', item_index, '].businessType')));
            SET unit_price_value = JSON_UNQUOTE(JSON_EXTRACT(legacy_json, CONCAT('$[', item_index, '].unitPrice')));
            SET amount_value = COALESCE(JSON_EXTRACT(legacy_json, CONCAT('$[', item_index, '].amount')) + 0, 0);
            SET contribution_value = COALESCE(JSON_EXTRACT(legacy_json, CONCAT('$[', item_index, '].contributionAmount')) + 0, 0);
            SET expected_date_value = JSON_UNQUOTE(JSON_EXTRACT(legacy_json, CONCAT('$[', item_index, '].expectedCompletionDate')));
            IF customer_name_value IS NOT NULL AND customer_name_value <> '' THEN
                SET business_key_value = MD5(CONCAT(legacy_user_id, '|', customer_name_value));
                SELECT COALESCE(MAX(version_no), 0) + 1, MAX(id)
                  INTO version_value, previous_id_value
                  FROM sales_business_report
                 WHERE business_key = business_key_value;
                INSERT INTO sales_business_report(
                    business_key, user_id, report_date, version_no, previous_version_id, change_type,
                    customer_name, business_type, unit_price, amount,
                    contribution_amount, expected_completion_date, is_completed
                ) VALUES (
                    business_key_value, legacy_user_id, legacy_report_date, version_value, previous_id_value,
                    IF(version_value = 1, 'NEW', 'UPDATE'),
                    customer_name_value, COALESCE(business_type_value, ''), unit_price_value,
                    amount_value, contribution_value, expected_date_value, 0
                );
            END IF;
            SET item_index = item_index + 1;
        END WHILE;
    END LOOP;
    CLOSE legacy_cursor;
END$$
DELIMITER ;

CALL migrate_legacy_business();
DROP PROCEDURE migrate_legacy_business;
DROP TABLE sales_business_report_legacy;
