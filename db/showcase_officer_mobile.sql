-- Showcase-only mapping for the four officer demo accounts.
-- Replace these shared numbers with each real officer's CRM phone number
-- before client deployment.
START TRANSACTION;

UPDATE asterisk.tbl_users
   SET u_mobile = '9520669947'
 WHERE (u_login_id, u_role) IN (
       ('NODAL', 35),
       ('PDO', 36),
       ('EO', 37),
       ('CEO', 38)
   )
   AND u_status = 'A'
   AND (u_mobile IS NULL OR TRIM(u_mobile) = '');

SELECT u_login_id, u_role, u_status, u_mobile
  FROM asterisk.tbl_users
 WHERE (u_login_id, u_role) IN (
       ('NODAL', 35),
       ('PDO', 36),
       ('EO', 37),
       ('CEO', 38)
   )
 ORDER BY u_role;

COMMIT;
