-- Apply once to KARNATAKA_PDO after citizen_intake_migration.sql.
-- Back up the database before applying. This migration adds account ownership
-- for new complaints only; it does not link existing complaints by phone.
USE KARNATAKA_PDO;

CREATE TABLE pdo_citizen_account (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    phone_number CHAR(10) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    password_salt VARBINARY(16) NOT NULL,
    password_hash VARBINARY(32) NOT NULL,
    password_iterations INT UNSIGNED NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_pdo_citizen_account_phone (phone_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE pdo_crm_data
    ADD COLUMN pdo_citizen_account_id BIGINT UNSIGNED NULL,
    ADD KEY idx_pdo_citizen_account (pdo_citizen_account_id);

DELIMITER ;;
CREATE PROCEDURE sp_citizen_complaint_create_for_account(
    IN p_caller_number VARCHAR(20),
    IN p_caller_name VARCHAR(200),
    IN p_taluka VARCHAR(1000),
    IN p_gram_panchayat VARCHAR(1000),
    IN p_category VARCHAR(200),
    IN p_complaint_remarks TEXT,
    IN p_token_hash CHAR(64),
    IN p_citizen_account_id BIGINT UNSIGNED
)
BEGIN
    DECLARE v_ticket_id VARCHAR(20);
    DECLARE v_ticket_series INT;
    DECLARE v_nodal_officer VARCHAR(1000);
    DECLARE v_nodal_number VARCHAR(45);
    DECLARE v_mapping_count INT DEFAULT 0;
    DECLARE v_category_count INT DEFAULT 0;
    DECLARE v_account_count INT DEFAULT 0;

    IF p_caller_number NOT REGEXP '^[0-9]{10}$'
       OR CHAR_LENGTH(TRIM(p_caller_name)) = 0
       OR CHAR_LENGTH(TRIM(p_taluka)) = 0
       OR CHAR_LENGTH(TRIM(p_gram_panchayat)) = 0
       OR CHAR_LENGTH(TRIM(p_category)) = 0
       OR CHAR_LENGTH(TRIM(p_complaint_remarks)) = 0
       OR p_token_hash NOT REGEXP '^[a-f0-9]{64}$'
       OR p_citizen_account_id IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid complaint details';
    END IF;

    SELECT COUNT(*)
      INTO v_account_count
      FROM pdo_citizen_account
     WHERE id = p_citizen_account_id
       AND phone_number = p_caller_number
       AND full_name = p_caller_name;

    IF v_account_count = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Citizen account not found';
    END IF;

    SELECT COUNT(*)
      INTO v_category_count
      FROM general_setting
     WHERE gn_type = 'CATEGORY'
       AND gn_text = p_category;

    IF v_category_count = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid complaint category';
    END IF;

    SELECT COUNT(*)
      INTO v_mapping_count
      FROM (
          SELECT pdo_nodal_officer, pdo_nodal_no1
            FROM pdo_village_data_new
           WHERE pdo_taluka = p_taluka
             AND pdo_gram_panchayat = p_gram_panchayat
             AND pdo_enabled = '1'
             AND IFNULL(pdo_nodal_officer, '') <> ''
             AND IFNULL(pdo_nodal_no1, '') <> ''
           GROUP BY pdo_nodal_officer, pdo_nodal_no1
      ) AS active_nodal_mappings;

    IF v_mapping_count <> 1 THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Location must map to exactly one active Nodal Officer';
    END IF;

    SELECT pdo_nodal_officer, pdo_nodal_no1
      INTO v_nodal_officer, v_nodal_number
      FROM pdo_village_data_new
     WHERE pdo_taluka = p_taluka
       AND pdo_gram_panchayat = p_gram_panchayat
       AND pdo_enabled = '1'
       AND IFNULL(pdo_nodal_officer, '') <> ''
       AND IFNULL(pdo_nodal_no1, '') <> ''
     LIMIT 1;

    INSERT INTO cm_ticket_id (ticket_month, ticket_series)
    VALUES (DATE_FORMAT(NOW(), '%Y%m'), 0)
    ON DUPLICATE KEY UPDATE id = id;

    UPDATE cm_ticket_id
       SET ticket_series = LAST_INSERT_ID(ticket_series + 1)
     WHERE ticket_month = DATE_FORMAT(NOW(), '%Y%m');
    SET v_ticket_series = LAST_INSERT_ID();
    SET v_ticket_id = CONCAT(
        DATE_FORMAT(NOW(), '%Y%m'),
        RIGHT(CONCAT('000000', v_ticket_series), 6)
    );

    INSERT INTO pdo_crm_data (
        pdo_ticket_id,
        pdo_caller_number,
        pdo_agent_number,
        pdo_caller_name,
        pdo_taluka,
        pdo_gram_panchayat,
        pdo_complaint_remarks,
        pdo_creation_date,
        pdo_created_by,
        pdo_assigned_to_agent,
        pdo_nodal_remarks,
        pdo_complaint_status,
        pdo_last_modified_by,
        pdo_last_modified_at,
        issue_category,
        nodal_officer,
        nodal_officer_number,
        nodal_officer_date,
        pdo_current_status,
        pdo_submission_source,
        pdo_citizen_token_hash,
        pdo_citizen_account_id
    ) VALUES (
        v_ticket_id,
        p_caller_number,
        '',
        p_caller_name,
        p_taluka,
        p_gram_panchayat,
        p_complaint_remarks,
        NOW(),
        'Citizen',
        '',
        '',
        '',
        'Citizen',
        NOW(),
        p_category,
        v_nodal_officer,
        v_nodal_number,
        NOW(),
        'PDO_ASSIGN_PENDING',
        'CITIZEN',
        p_token_hash,
        p_citizen_account_id
    );

    INSERT INTO pdo_crm_history (
        pdo_ticket_id,
        pdo_caller_number,
        pdo_agent_number,
        pdo_caller_name,
        pdo_taluka,
        pdo_gram_panchayat,
        pdo_complaint_remarks,
        pdo_creation_date,
        pdo_created_by,
        pdo_assigned_to_agent,
        pdo_nodal_remarks,
        pdo_complaint_status,
        pdo_last_modified_by,
        pdo_last_modified_at,
        issue_category,
        nodal_officer,
        nodal_officer_number,
        nodal_officer_date,
        pdo_current_status,
        action_by,
        action_at
    )
    SELECT
        pdo_ticket_id,
        pdo_caller_number,
        pdo_agent_number,
        pdo_caller_name,
        pdo_taluka,
        pdo_gram_panchayat,
        pdo_complaint_remarks,
        pdo_creation_date,
        pdo_created_by,
        pdo_assigned_to_agent,
        pdo_nodal_remarks,
        pdo_complaint_status,
        pdo_last_modified_by,
        pdo_last_modified_at,
        issue_category,
        nodal_officer,
        nodal_officer_number,
        nodal_officer_date,
        pdo_current_status,
        'Citizen',
        NOW()
      FROM pdo_crm_data
     WHERE pdo_ticket_id = v_ticket_id;

    SELECT v_ticket_id AS ticket_id;
END;;
DELIMITER ;
