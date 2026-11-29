BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM requests WHERE application_number = 'SCHEDULING-DEMO') THEN
        RAISE EXCEPTION 'Demo data already exists. Use a fresh demo Compose project.';
    END IF;
END;
$$;

INSERT INTO users (first_name, last_name, email)
VALUES ('Demo', 'Applicant', 'applicant@example.test');

INSERT INTO requests (
    version, assistance_type_code, amount, deadline, situation_description, need_description,
    institution_name, application_number, data_processing_consent, created_at, status, user_id
)
SELECT
    0, 'MEDICAL', 10, CURRENT_DATE + 5, 'Demo situation', 'Demo need',
    'Demo institution', 'SCHEDULING-DEMO', TRUE, LOCALTIMESTAMP - INTERVAL '2 days',
    'PENDING_VERIFICATION', id
FROM users
WHERE email = 'applicant@example.test';

INSERT INTO request_documents (file_name, file_url, request_id)
SELECT fixture.file_name, fixture.file_url, r.id
FROM requests r
CROSS JOIN (VALUES ('valid.pdf', 'https://example.test/valid.pdf'),
                   ('invalid.pdf', 'file:///invalid.pdf')) AS fixture(file_name, file_url)
WHERE r.application_number = 'SCHEDULING-DEMO';

INSERT INTO fundraiser (request_id, status, created_at)
SELECT id, 'PENDING_ASSIGNMENT', LOCALTIMESTAMP - INTERVAL '2 days'
FROM requests
WHERE application_number = 'SCHEDULING-DEMO';

WITH task AS (
    INSERT INTO mailing_task (subject, message_body, status, created_at)
    VALUES ('Scheduling demo', 'Test mail for the ShedLock demo', 'PENDING', LOCALTIMESTAMP)
    RETURNING id
)
INSERT INTO mailing_recipient (task_id, email, status, retry_count)
SELECT task.id, fixture.email, 'PENDING', 0
FROM task
CROSS JOIN (VALUES ('direct@example.test'), ('retry@example.test')) AS fixture(email);

COMMIT;
