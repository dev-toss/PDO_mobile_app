USE KARNATAKA_PDO_MOBILE;

-- Remove legacy procedures no longer used by the current application.
DROP PROCEDURE IF EXISTS sp_data_nodal_assign_eo;
DROP PROCEDURE IF EXISTS sp_data_nodal_fetch;
DROP PROCEDURE IF EXISTS sp_data_nodal_history;
DROP PROCEDURE IF EXISTS sp_data_nodal_rtm;
DROP PROCEDURE IF EXISTS sp_citizen_complaint_create;
DROP PROCEDURE IF EXISTS sp_citizen_complaint_create_for_account;
DROP PROCEDURE IF EXISTS sp_data_fetch;
DROP PROCEDURE IF EXISTS sp_data_rtm;
DROP PROCEDURE IF EXISTS sp_data_save;
DROP PROCEDURE IF EXISTS sp_data_saveold;
DROP PROCEDURE IF EXISTS sp_data_update;

-- Remove legacy Nodal columns after active procedures were rewritten.
ALTER TABLE pdo_village_data_new
    DROP COLUMN pdo_nodal_code,
    DROP COLUMN pdo_nodal_officer,
    DROP COLUMN pdo_nodal_no1;

ALTER TABLE pdo_village_data_history
    DROP COLUMN pdo_nodal_officer,
    DROP COLUMN pdo_nodal_no1;

ALTER TABLE pdo_crm_data
    DROP COLUMN pdo_nodal_remarks,
    DROP COLUMN nodal_officer,
    DROP COLUMN nodal_officer_number,
    DROP COLUMN nodal_officer_date,
    DROP COLUMN pdo_verified_by_nodal;

ALTER TABLE pdo_crm_history
    DROP COLUMN pdo_nodal_remarks,
    DROP COLUMN nodal_officer,
    DROP COLUMN nodal_officer_number,
    DROP COLUMN nodal_officer_date,
    DROP COLUMN pdo_verified_by_nodal;
