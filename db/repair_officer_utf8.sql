-- UTF-8 repair helper for officer_account_master.
-- Run the SELECT first and verify the preview before running the UPDATE.
USE KARNATAKA_PDO_MOBILE;
SET NAMES utf8mb4;

SELECT id, officer_name AS current_name,
       CONVERT(CONVERT(officer_name USING latin1) USING utf8mb4) AS repaired_name
FROM officer_account_master
WHERE officer_name REGEXP 'à|â|ð|Ã|Â';

-- After reviewing the preview, repair only confirmed mojibake rows:
-- UPDATE officer_account_master
-- SET officer_name = CONVERT(CONVERT(officer_name USING latin1) USING utf8mb4),
--     updated_at = NOW()
-- WHERE officer_name REGEXP 'à|â|ð|Ã|Â';
