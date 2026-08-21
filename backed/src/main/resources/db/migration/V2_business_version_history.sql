-- PostgreSQL version-history compatibility migration.
-- The old MySQL procedure was removed so it cannot be executed against
-- PostgreSQL by mistake. Version-history columns are part of the main schema.
ALTER TABLE IF EXISTS sales_business_report
    ADD COLUMN IF NOT EXISTS business_key CHAR(36),
    ADD COLUMN IF NOT EXISTS version_no INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS previous_version_id BIGINT,
    ADD COLUMN IF NOT EXISTS change_type VARCHAR(20) NOT NULL DEFAULT 'NEW',
    ADD COLUMN IF NOT EXISTS is_completed SMALLINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_business_user_date
    ON sales_business_report(user_id, report_date);
CREATE INDEX IF NOT EXISTS idx_business_previous
    ON sales_business_report(previous_version_id);
