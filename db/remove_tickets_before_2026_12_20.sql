-- Destructive cleanup requested for the pre-20-Dec-2026 dataset.
-- This removes old tickets and related database rows only.
USE KARNATAKA_PDO_MOBILE;

DELETE r FROM pdo_citizen_routing_reference r
JOIN pdo_crm_data d ON d.pdo_ticket_id = r.ticket_id
WHERE d.pdo_creation_date < '2026-12-20 00:00:00';

DELETE h FROM pdo_crm_history h
JOIN pdo_crm_data d ON d.pdo_ticket_id = h.pdo_ticket_id
WHERE d.pdo_creation_date < '2026-12-20 00:00:00';

DELETE a FROM pdo_ticket_audit a
JOIN pdo_crm_data d ON d.pdo_ticket_id = a.ticket_id
WHERE d.pdo_creation_date < '2026-12-20 00:00:00';

DELETE FROM pdo_crm_data
WHERE pdo_creation_date < '2026-12-20 00:00:00';
