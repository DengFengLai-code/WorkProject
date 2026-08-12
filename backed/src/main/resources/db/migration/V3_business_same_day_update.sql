-- 业务版本支持同一天重复保存时更新当日 UPDATE 记录。
-- 仅在旧表尚无 updated_at 字段时执行一次（兼容 MySQL 5.7）。
ALTER TABLE sales_business_report
    ADD COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
    ON UPDATE CURRENT_TIMESTAMP AFTER created_at;
