-- For databases created before V1 existed: V1 skips tables that are already there,
-- so every column added to an existing table since then is added here (a no-op on new databases).

-- Applicant contact phone (shown to the fund that booked the request) and e-mail confirmation.
ALTER TABLE users ADD COLUMN IF NOT EXISTS phone VARCHAR(20);
ALTER TABLE users ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE fund_representatives ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT TRUE;

-- Assignment history: closing comment (was 20261113_assignment_comments.sql) and the amount still missing.
ALTER TABLE fundraiser_assignment ADD COLUMN IF NOT EXISTS closing_comment VARCHAR(500);
ALTER TABLE fundraiser_assignment ALTER COLUMN return_reason TYPE VARCHAR(500);
ALTER TABLE fundraiser_assignment ADD COLUMN IF NOT EXISTS shortfall_amount NUMERIC(19, 2);

-- Mailing retries.
ALTER TABLE mailing_recipient ADD COLUMN IF NOT EXISTS retry_count INTEGER NOT NULL DEFAULT 0;
