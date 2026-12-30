-- Run with the mobile schema selected, alongside the matching citizen page.
-- Back up the affected rows first: the deployed tables use MyISAM.
UPDATE general_setting
SET gn_text = 'V-B Gram (NAREGA)', gn_value = 'V-B Gram (NAREGA)'
WHERE gn_type = 'CATEGORY' AND TRIM(gn_text) = 'VB GRAM G';

UPDATE pdo_crm_data SET issue_category = 'V-B Gram (NAREGA)'
WHERE TRIM(issue_category) = 'VB GRAM G';

UPDATE pdo_crm_history SET issue_category = 'V-B Gram (NAREGA)'
WHERE TRIM(issue_category) = 'VB GRAM G';
