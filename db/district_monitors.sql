-- Set @ds_mobile, @pd_mobile and @cpo_mobile to distinct ten-digit strings.
-- Run in the mobile database. Supply three OfficerCrypto.encrypt outputs as
-- session variables, using the target deployment's key. Never use plaintext.
-- Existing mobile numbers are skipped (including disabled or other-role accounts).
USE KARNATAKA_PDO_MOBILE;

INSERT INTO officer_account_master
    (mobile_number, officer_name, role_code, role_name, password_ciphertext, status)
SELECT seed.mobile, seed.title, seed.code, seed.role_name, seed.ciphertext, 'A'
FROM (
    SELECT @ds_mobile AS mobile, 'Deputy Secretary' AS title, 45 AS code,
           'DS' AS role_name, @ds_ciphertext AS ciphertext
    UNION ALL
    SELECT @pd_mobile, 'Project Director', 46, 'PD', @pd_ciphertext
    UNION ALL
    SELECT @cpo_mobile, 'Chief Planning Officer', 47, 'CPO', @cpo_ciphertext
) seed
LEFT JOIN officer_account_master existing ON existing.mobile_number = seed.mobile
WHERE existing.id IS NULL AND LENGTH(seed.ciphertext) >= 40
  AND seed.mobile REGEXP '^[0-9]{10}$';

SELECT mobile_number, role_code, role_name, status
FROM officer_account_master
WHERE mobile_number IN (@ds_mobile, @pd_mobile, @cpo_mobile)
ORDER BY mobile_number;
