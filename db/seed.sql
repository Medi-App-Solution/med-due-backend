-- Medi-App backend - development seed data
--
-- Apply explicitly to a local or shared development database after migrations:
--
--   psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f db/seed.sql
--
-- Do not apply this file to a production database. The demo account is
-- demo@med-due.local with the local-only password "demo-password".

INSERT INTO users (email, password_hash)
VALUES ('demo@med-due.local', '$2y$12$LgTwhmfbM1Poj5VqYXVWQeAc1L0H6Lxh0hZMe2riOr8J3mYP.rDce')
ON CONFLICT DO NOTHING;

INSERT INTO medications (gtin, name, manufacturer, active_ingredient)
VALUES
    ('4006381333931', 'Ibuprofen 400 mg', 'Demo Pharma', 'Ibuprofen'),
    ('4012345678901', 'Paracetamol 500 mg', 'Demo Pharma', 'Paracetamol'),
    ('5901234123457', 'Amoxicillin 500 mg', 'Demo Pharma', 'Amoxicillin')
ON CONFLICT DO NOTHING;

INSERT INTO medication_user (user_id, medication_id, name, disposal_date, comments)
SELECT users.id, medications.id, medications.name, seed.disposal_date, seed.comments
FROM (
    VALUES
        ('4006381333931', DATE '2027-03-31', 'Keep in the original packaging'),
        ('4012345678901', DATE '2027-06-30', 'Stored in the bathroom cabinet'),
        ('5901234123457', DATE '2027-09-30', 'Finish the course before disposal')
) AS seed(gtin, disposal_date, comments)
JOIN medications ON medications.gtin = seed.gtin
JOIN users ON lower(users.email) = lower('demo@med-due.local')
WHERE NOT EXISTS (
    SELECT 1
    FROM medication_user
    WHERE medication_user.user_id = users.id
      AND medication_user.medication_id = medications.id
      AND medication_user.disposal_date = seed.disposal_date
);

INSERT INTO notifications (medication_user_id, type, scheduled_for)
SELECT medication_user.id, 'DISPOSAL_REMINDER', medication_user.disposal_date
FROM medication_user
JOIN users ON users.id = medication_user.user_id
WHERE lower(users.email) = lower('demo@med-due.local')
ON CONFLICT (medication_user_id, type, scheduled_for) DO NOTHING;

INSERT INTO device_tokens (user_id, token, platform)
SELECT users.id, 'demo-device-token', 'ANDROID'
FROM users
WHERE lower(users.email) = lower('demo@med-due.local')
ON CONFLICT DO NOTHING;
