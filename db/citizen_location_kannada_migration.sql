-- Replace only the showcase placeholder location labels with their Kannada
-- equivalents. The location values are used by the routing procedures, so the
-- same values are updated in the mapping table used by lookups and routing.
USE KARNATAKA_PDO;

START TRANSACTION;

UPDATE pdo_village_data_new
   SET pdo_taluka = 'ತಾಲೂಕು'
 WHERE pdo_enabled = '1'
   AND LOWER(TRIM(pdo_taluka)) IN ('taluka', 'taluk');

UPDATE pdo_village_data_new
   SET pdo_gram_panchayat = 'ಗ್ರಾಮ ಪಂಚಾಯಿತಿ'
 WHERE pdo_enabled = '1'
   AND LOWER(TRIM(pdo_gram_panchayat)) IN ('panchayar', 'panchayat', 'gram panchayat');

COMMIT;

SELECT pdo_taluka, pdo_gram_panchayat, COUNT(*) AS active_mappings
  FROM pdo_village_data_new
 WHERE pdo_enabled = '1'
   AND (pdo_taluka = 'ತಾಲೂಕು' OR pdo_gram_panchayat = 'ಗ್ರಾಮ ಪಂಚಾಯಿತಿ')
 GROUP BY pdo_taluka, pdo_gram_panchayat;
