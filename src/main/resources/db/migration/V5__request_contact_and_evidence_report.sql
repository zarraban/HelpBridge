-- Request: official contact of the institution and optional extra information for the check.
ALTER TABLE requests ADD COLUMN IF NOT EXISTS institution_contact VARCHAR(150);
ALTER TABLE requests ADD COLUMN IF NOT EXISTS additional_info VARCHAR(1000);

-- Evidence: a named report with a description and a link, next to the photo and the receipt.
ALTER TABLE evidences ADD COLUMN IF NOT EXISTS report_title VARCHAR(200);
ALTER TABLE evidences ADD COLUMN IF NOT EXISTS report_description VARCHAR(1000);
ALTER TABLE evidences ADD COLUMN IF NOT EXISTS report_url VARCHAR(500);
