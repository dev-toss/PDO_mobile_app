-- Destructive test reset: removes all complaint/ticket data only.
-- Preserves citizen accounts, officer accounts, village/RWS mappings and SLA configuration.
-- Take a database backup before running this script.

USE KARNATAKA_PDO_MOBILE;

SELECT 'BEFORE RESET' AS reset_phase,
       (SELECT COUNT(*) FROM pdo_crm_data) AS current_tickets,
       (SELECT COUNT(*) FROM pdo_crm_history) AS current_history_rows,
       (SELECT COUNT(*) FROM pdo_ticket_audit) AS current_audit_rows,
       (SELECT COUNT(*) FROM pdo_citizen_routing_reference) AS current_routing_rows;

SET @old_foreign_key_checks = @@FOREIGN_KEY_CHECKS;
SET FOREIGN_KEY_CHECKS = 0;
START TRANSACTION;

-- Delete dependent ticket records first.
DELETE FROM pdo_citizen_routing_reference;
DELETE FROM pdo_ticket_audit;
DELETE FROM pdo_crm_history;
DELETE FROM pdo_crm_data;

-- Reset ticket numbering because the database is being prepared from scratch.
DELETE FROM cm_ticket_id;

COMMIT;
SET FOREIGN_KEY_CHECKS = @old_foreign_key_checks;

SELECT 'AFTER RESET' AS reset_phase,
       (SELECT COUNT(*) FROM pdo_crm_data) AS remaining_tickets,
       (SELECT COUNT(*) FROM pdo_crm_history) AS remaining_history_rows,
       (SELECT COUNT(*) FROM pdo_ticket_audit) AS remaining_audit_rows,
       (SELECT COUNT(*) FROM pdo_citizen_routing_reference) AS remaining_routing_rows,
       (SELECT COUNT(*) FROM pdo_citizen_account) AS preserved_citizen_accounts,
       (SELECT COUNT(*) FROM officer_account_master) AS preserved_officer_accounts,
       (SELECT COUNT(*) FROM pdo_village_data_new) AS preserved_village_mappings;

-- Uploaded media files are stored on the server filesystem, not in these tables.
-- Remove old ticket folders from the configured upload.path separately if desired.
