-- The administrator's explanation of a rejected request, shown to the applicant.
ALTER TABLE requests ADD COLUMN IF NOT EXISTS rejection_comment VARCHAR(1000);

-- A fund can give a booked request back to the pool: its fundraiser becomes CANCELLED.
ALTER TABLE fundraiser DROP CONSTRAINT IF EXISTS fundraiser_status_check;
ALTER TABLE fundraiser ADD CONSTRAINT fundraiser_status_check
    CHECK (status IN ('PENDING_ASSIGNMENT', 'IN_PROGRESS', 'CLOSED', 'CANCELLED'));
