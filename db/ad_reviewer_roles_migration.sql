-- Assistant Director reviewer roles and Taluk reviewer contacts.
-- Run in KARNATAKA_PDO_MOBILE after the existing officer and direct-routing migrations.
-- Set @ad_nrega_<taluk> and @ad_pr_<taluk> as ten-digit strings in this session.
-- Missing or invalid numbers leave the corresponding mappings untouched.
-- User Master role codes: AD-NREGA=43, AD-PR=44. Passwords are intentionally
-- not seeded; create the corresponding officer accounts through User Master.
USE KARNATAKA_PDO_MOBILE;

ALTER TABLE pdo_citizen_routing_reference
    MODIFY recipient_role VARCHAR(20) NOT NULL;

CREATE TABLE IF NOT EXISTS pdo_taluk_reviewing_officer (
    reviewer_role VARCHAR(20) NOT NULL,
    taluk VARCHAR(100) NOT NULL,
    officer_name VARCHAR(200) NOT NULL,
    mobile_number VARCHAR(20) NOT NULL,
    enabled CHAR(1) NOT NULL DEFAULT '1',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (reviewer_role, taluk),
    KEY idx_taluk_reviewing_officer_taluk (taluk, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO pdo_taluk_reviewing_officer
    (reviewer_role, taluk, officer_name, mobile_number)
SELECT seed.reviewer_role, seed.taluk, seed.officer_name, seed.mobile_number
FROM (
    SELECT 'AD-NREGA' AS reviewer_role, CONVERT(UNHEX('E0B29AE0B2B3E0B38DE0B2B3E0B295E0B386E0B2B0E0B386') USING utf8mb4) AS taluk,
           'Assistant Director - NREGA' AS officer_name, @ad_nrega_challakere AS mobile_number
    UNION ALL SELECT 'AD-PR', CONVERT(UNHEX('E0B29AE0B2B3E0B38DE0B2B3E0B295E0B386E0B2B0E0B386') USING utf8mb4),
           'Assistant Director - Panchayath Raj', @ad_pr_challakere
    UNION ALL SELECT 'AD-NREGA', CONVERT(UNHEX('E0B29AE0B2BFE0B2A4E0B38DE0B2B0E0B2A6E0B381E0B2B0E0B38DE0B297') USING utf8mb4),
           'Assistant Director - NREGA', @ad_nrega_chitradurga
    UNION ALL SELECT 'AD-PR', CONVERT(UNHEX('E0B29AE0B2BFE0B2A4E0B38DE0B2B0E0B2A6E0B381E0B2B0E0B38DE0B297') USING utf8mb4),
           'Assistant Director - Panchayath Raj', @ad_pr_chitradurga
    UNION ALL SELECT 'AD-NREGA', CONVERT(UNHEX('E0B2B9E0B2BFE0B2B0E0B2BFE0B2AFE0B382E0B2B0E0B381') USING utf8mb4),
           'Assistant Director - NREGA', @ad_nrega_hiriyur
    UNION ALL SELECT 'AD-PR', CONVERT(UNHEX('E0B2B9E0B2BFE0B2B0E0B2BFE0B2AFE0B382E0B2B0E0B381') USING utf8mb4),
           'Assistant Director - Panchayath Raj', @ad_pr_hiriyur
    UNION ALL SELECT 'AD-NREGA', CONVERT(UNHEX('E0B2B9E0B38AE0B2B3E0B2B2E0B38DE0B295E0B386E0B2B0E0B386') USING utf8mb4),
           'Assistant Director - NREGA', @ad_nrega_holalkere
    UNION ALL SELECT 'AD-PR', CONVERT(UNHEX('E0B2B9E0B38AE0B2B3E0B2B2E0B38DE0B295E0B386E0B2B0E0B386') USING utf8mb4),
           'Assistant Director - Panchayath Raj', @ad_pr_holalkere
    UNION ALL SELECT 'AD-NREGA', CONVERT(UNHEX('E0B2B9E0B38AE0B2B8E0B2A6E0B381E0B2B0E0B38DE0B297') USING utf8mb4),
           'Assistant Director - NREGA', @ad_nrega_hosadurga
    UNION ALL SELECT 'AD-PR', CONVERT(UNHEX('E0B2B9E0B38AE0B2B8E0B2A6E0B381E0B2B0E0B38DE0B297') USING utf8mb4),
           'Assistant Director - Panchayath Raj', @ad_pr_hosadurga
    UNION ALL SELECT 'AD-NREGA', CONVERT(UNHEX('E0B2AEE0B38AE0B2B3E0B295E0B2BEE0B2B2E0B38DE0B2AEE0B382E0B2B0E0B381') USING utf8mb4),
           'Assistant Director - NREGA', @ad_nrega_molakalmuru
    UNION ALL SELECT 'AD-PR', CONVERT(UNHEX('E0B2AEE0B38AE0B2B3E0B295E0B2BEE0B2B2E0B38DE0B2AEE0B382E0B2B0E0B381') USING utf8mb4),
           'Assistant Director - Panchayath Raj', @ad_pr_molakalmuru
) seed
WHERE seed.mobile_number REGEXP '^[0-9]{10}$'
ON DUPLICATE KEY UPDATE
    officer_name = VALUES(officer_name),
    mobile_number = VALUES(mobile_number),
    enabled = '1';
