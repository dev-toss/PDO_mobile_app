-- RWS single-table migration.
-- RWS contacts live on pdo_village_data_new; do not create a separate
-- rws_engineer_gp_mapping table.
USE KARNATAKA_PDO_MOBILE;

ALTER TABLE pdo_village_data_new
    ADD COLUMN rws_engineer_name VARCHAR(200) CHARACTER SET utf8mb4 NULL,
    ADD COLUMN rws_engineer_designation VARCHAR(50) CHARACTER SET utf8mb4 NULL,
    ADD COLUMN rws_engineer_phone VARCHAR(20) NULL,
    ADD COLUMN rws_aee_name VARCHAR(200) CHARACTER SET utf8mb4 NULL,
    ADD COLUMN rws_aee_phone VARCHAR(20) NULL,
    ADD COLUMN rws_ee_name VARCHAR(200) CHARACTER SET utf8mb4 NULL,
    ADD COLUMN rws_ee_phone VARCHAR(20) NULL;

ALTER TABLE pdo_village_data_history
    ADD COLUMN rws_engineer_name VARCHAR(200) CHARACTER SET utf8mb4 NULL,
    ADD COLUMN rws_engineer_designation VARCHAR(50) CHARACTER SET utf8mb4 NULL,
    ADD COLUMN rws_engineer_phone VARCHAR(20) NULL,
    ADD COLUMN rws_aee_name VARCHAR(200) CHARACTER SET utf8mb4 NULL,
    ADD COLUMN rws_aee_phone VARCHAR(20) NULL,
    ADD COLUMN rws_ee_name VARCHAR(200) CHARACTER SET utf8mb4 NULL,
    ADD COLUMN rws_ee_phone VARCHAR(20) NULL;

SELECT COUNT(*) AS merged_rws_rows
FROM pdo_village_data_new
WHERE COALESCE(rws_engineer_phone, '') <> '';
