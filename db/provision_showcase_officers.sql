-- SHOWCASE ONLY. Creates mobile-number logins for enabled Nodal/PDO/EO mappings.
-- Each generated account inherits that role's demo password ciphertext from
-- the existing demo account (IDs 12, 13, 14). Never use this shared-password
-- provisioning approach for client production.
USE KARNATAKA_PDO;

START TRANSACTION;

DROP TEMPORARY TABLE IF EXISTS tmp_showcase_role_templates;
DROP TEMPORARY TABLE IF EXISTS tmp_showcase_officers;

CREATE TEMPORARY TABLE tmp_showcase_role_templates AS
SELECT id, u_role, u_password, u_status, u_fail_attempt, u_update_date,
       u_no_days, u_login_name, u_session_id, u_balance, u_disable_date,
       u_enable_date, u_type, u_chart_selection, u_user_type,
       u_reporting_to, u_password_update, baaz_user_type
  FROM asterisk.tbl_users
 WHERE (id, u_role) IN ((12, 35), (13, 36), (14, 37));

-- Convert the four named showcase accounts to the numeric login IDs already
-- recorded in u_mobile. These predicates ensure each row is the expected role.
UPDATE asterisk.tbl_users
   SET u_login_id = u_mobile
 WHERE (id = 12 AND u_login_id = 'NODAL' AND u_role = 35)
    OR (id = 13 AND u_login_id = 'PDO' AND u_role = 36)
    OR (id = 14 AND u_login_id = 'EO' AND u_role = 37)
    OR (id = 15 AND u_login_id = 'CEO' AND u_role = 38);

CREATE TEMPORARY TABLE tmp_showcase_officers AS
SELECT role_code, officer_number, MIN(officer_name) AS officer_name
  FROM (
      SELECT 35 AS role_code, TRIM(pdo_nodal_no1) AS officer_number,
             TRIM(pdo_nodal_officer) AS officer_name
        FROM pdo_village_data_new
       WHERE pdo_enabled = '1'
         AND COALESCE(TRIM(pdo_nodal_no1), '') REGEXP '^[0-9]{10}$'
         AND COALESCE(TRIM(pdo_nodal_officer), '') <> ''
      UNION ALL
      SELECT 36, TRIM(pdo_pdo_no1), TRIM(pdo_pdo_officer)
        FROM pdo_village_data_new
       WHERE pdo_enabled = '1'
         AND COALESCE(TRIM(pdo_pdo_no1), '') REGEXP '^[0-9]{10}$'
         AND COALESCE(TRIM(pdo_pdo_officer), '') <> ''
      UNION ALL
      SELECT 37, TRIM(pdo_eo_no1), TRIM(pdo_eo_officer)
        FROM pdo_village_data_new
       WHERE pdo_enabled = '1'
         AND COALESCE(TRIM(pdo_eo_no1), '') REGEXP '^[0-9]{10}$'
         AND COALESCE(TRIM(pdo_eo_officer), '') <> ''
  ) AS mapped_officers
 GROUP BY role_code, officer_number;

INSERT INTO asterisk.tbl_users (
    u_login_id, u_password, u_role, u_status, u_fail_attempt, u_update_date,
    u_no_days, u_login_name, u_session_id, u_balance, u_disable_date,
    u_enable_date, u_creation_date, u_type, u_chart_selection, u_mobile,
    u_user_type, u_reporting_to, u_password_update, baaz_user_type
)
SELECT o.officer_number, t.u_password, o.role_code, 'A', 0, t.u_update_date,
       t.u_no_days, o.officer_number, NULL, t.u_balance, t.u_disable_date,
       t.u_enable_date, NOW(), t.u_type, t.u_chart_selection,
       o.officer_number, t.u_user_type, t.u_reporting_to,
       t.u_password_update, t.baaz_user_type
  FROM tmp_showcase_officers o
  JOIN tmp_showcase_role_templates t ON t.u_role = o.role_code
 WHERE NOT EXISTS (
       SELECT 1 FROM asterisk.tbl_users existing
        WHERE existing.u_login_id = o.officer_number
 );

SELECT id, u_login_id, u_login_name, u_role, u_status, u_mobile
  FROM asterisk.tbl_users
 WHERE u_role IN (35, 36, 37, 38)
 ORDER BY u_role, u_login_name;

DROP TEMPORARY TABLE tmp_showcase_officers;
DROP TEMPORARY TABLE tmp_showcase_role_templates;

COMMIT;
