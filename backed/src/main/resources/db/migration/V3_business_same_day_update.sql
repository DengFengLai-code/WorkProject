-- PostgreSQL compatibility migration for same-day business updates.
-- The main schema already includes this column; this remains safe to run
-- against an older PostgreSQL installation.
ALTER TABLE IF EXISTS sales_business_report
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
