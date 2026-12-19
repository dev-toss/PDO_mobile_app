-- Apply after citizen_accounts_migration.sql and pdo_evidence_audit_migration.sql.
-- Existing tickets are not rerouted.
-- This procedure is used only by the Android citizen app.
USE KARNATAKA_PDO_MOBILE;
-- EO references are jurisdiction-specific. CEO oversight is system-wide.
CREATE TABLE IF NOT EXISTS pdo_citizen_routing_reference (
    ticket_id VARCHAR(20) NOT NULL,
    recipient_role VARCHAR(3) NOT NULL,
    recipient_number VARCHAR(45),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (ticket_id, recipient_role)
) ENGINE=InnoDB;
DELIMITER ;;
DROP PROCEDURE IF EXISTS sp_citizen_mobile_complaint_create_for_account;;
CREATE PROCEDURE sp_citizen_mobile_complaint_create_for_account(
    IN p_caller_number VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_caller_name VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_taluka VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_gram_panchayat VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_category VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_complaint_remarks TEXT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_token_hash CHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_citizen_account_id BIGINT UNSIGNED
)
BEGIN
    DECLARE v_ticket_id VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_ticket_series INT;
    DECLARE v_pdo_name VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_pdo_number VARCHAR(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_eo_number VARCHAR(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_eo_name VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_nodal_name VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_nodal_number VARCHAR(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_mapping_count INT DEFAULT 0;
    DECLARE v_category_count INT DEFAULT 0;
    DECLARE v_account_count INT DEFAULT 0;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;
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
       AND CONVERT(gn_text USING utf8mb4) COLLATE utf8mb4_unicode_ci = p_category;

    IF v_category_count = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid complaint category';
    END IF;

    SELECT COUNT(*), MIN(pdo_name), MIN(pdo_number), MIN(eo_name), MIN(eo_number), MIN(nodal_name), MIN(nodal_number)
      INTO v_mapping_count, v_pdo_name, v_pdo_number, v_eo_name, v_eo_number, v_nodal_name, v_nodal_number
      FROM (
          SELECT DISTINCT TRIM(pdo_pdo_officer) AS pdo_name,
                 TRIM(pdo_pdo_no1) AS pdo_number, TRIM(pdo_eo_officer) AS eo_name,
                 TRIM(pdo_eo_no1) AS eo_number,
                 TRIM(pdo_nodal_officer) AS nodal_name, TRIM(pdo_nodal_no1) AS nodal_number
            FROM pdo_village_data_new
           WHERE pdo_taluka = p_taluka AND pdo_gram_panchayat = p_gram_panchayat
             AND pdo_enabled = '1'
      ) AS routes;

    IF v_mapping_count <> 1 OR COALESCE(v_pdo_name,'') = ''
       OR COALESCE(v_pdo_number,'') = '' OR COALESCE(v_eo_name,'') = ''
       OR COALESCE(v_eo_number,'') = '' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Missing or ambiguous citizen officer mapping';
    END IF;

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
        pdo_pdo_assigned,
        pdo_pdo_mobile_number,
        pdo_pdo_assigned_date,
        pdo_eo_assigned,
        pdo_eo_number,
        pdo_eo_assigned_date,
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
        'Pending',
        'Citizen',
        NOW(),
        p_category,
        COALESCE(v_nodal_name,''),
        COALESCE(v_nodal_number,''),
        v_pdo_name,
        v_pdo_number,
        NOW(),
        v_eo_name,
        v_eo_number,
        NOW(),
        'PDO_ACCEPTANCE_PENDING',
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
        pdo_pdo_assigned,
        pdo_pdo_mobile_number,
        pdo_pdo_assigned_date,
        pdo_eo_assigned,
        pdo_eo_number,
        pdo_eo_assigned_date,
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
        pdo_pdo_assigned,
        pdo_pdo_mobile_number,
        pdo_pdo_assigned_date,
        pdo_eo_assigned,
        pdo_eo_number,
        pdo_eo_assigned_date,
        pdo_current_status,
        'Citizen',
        NOW()
      FROM pdo_crm_data
     WHERE pdo_ticket_id = v_ticket_id;

    INSERT INTO pdo_citizen_routing_reference (ticket_id, recipient_role, recipient_number)
    VALUES (v_ticket_id, 'EO', v_eo_number), (v_ticket_id, 'CEO', NULL);
    INSERT INTO pdo_ticket_audit
        (ticket_id, action_type, action_by, previous_status, new_status)
    VALUES
        (v_ticket_id, 'COMPLAINT_CREATED', p_caller_number, NULL, 'PDO_ACCEPTANCE_PENDING'),
        (v_ticket_id, 'PDO_ASSIGNED', 'System', 'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING'),
        (v_ticket_id, 'EO_REFERENCED', 'System', 'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING'),
        (v_ticket_id, 'CEO_REFERENCED', 'System', 'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING');
    COMMIT;
    SELECT v_ticket_id AS ticket_id;
END;;
DELIMITER ;

DELIMITER ;;
DROP PROCEDURE IF EXISTS sp_pdo_mobile_data_update;;
CREATE PROCEDURE sp_pdo_mobile_data_update(
    IN p_ticket_id VARCHAR(20), IN p_caller_number VARCHAR(20),
    IN p_agent_number VARCHAR(20), IN p_caller_name VARCHAR(200),
    IN p_taluka VARCHAR(100), IN p_gram_panchayat VARCHAR(100),
    IN p_complaint_remarks VARCHAR(1000), IN p_pdo_assigned VARCHAR(200),
    IN p_pdo_remarks VARCHAR(1000), IN p_complaint_status VARCHAR(20),
    IN p_modified_by VARCHAR(200), IN p_category VARCHAR(100),
    IN p_mobile_number VARCHAR(20), IN p_before_image_path VARCHAR(255),
    IN p_after_image_path VARCHAR(255)
)
BEGIN
    DECLARE v_started_at DATETIME(6);
    SET v_started_at = NOW(6);

    /*
     * The shared procedure is still used here for its field/file update
     * logic, but it also writes browser/Nodal history.  Mobile tickets must
     * expose only the direct Citizen -> PDO -> EO transition, so remove the
     * history rows produced by this delegated call before writing the single
     * mobile history snapshot below.
     */
    CALL sp_pdo_data_update(
        p_ticket_id, p_caller_number, p_agent_number, p_caller_name,
        p_taluka, p_gram_panchayat, p_complaint_remarks, p_pdo_assigned,
        p_pdo_remarks, p_complaint_status, p_modified_by, p_category,
        p_mobile_number, p_before_image_path, p_after_image_path
    );

    IF p_complaint_status IN ('Resolved', 'Resolved_Reworked') THEN
        DELETE FROM pdo_crm_history
         WHERE pdo_ticket_id = p_ticket_id
           AND action_by = p_modified_by
           AND action_at >= v_started_at;

        UPDATE pdo_crm_data
           SET pdo_current_status = 'EO_REVIEW_PENDING',
               pdo_eo_assigned_date = NOW(),
               pdo_eo_verification_date = NOW(),
               pdo_last_modified_by = p_modified_by,
               pdo_last_modified_at = NOW()
         WHERE pdo_ticket_id = p_ticket_id
           AND pdo_submission_source = 'CITIZEN';

        INSERT INTO pdo_crm_history (
            pdo_ticket_id, pdo_caller_number, pdo_agent_number,
            pdo_caller_name, pdo_taluka, pdo_gram_panchayat,
            pdo_complaint_remarks, pdo_creation_date, pdo_created_by,
            pdo_assigned_to_agent, pdo_pdo_assigned, pdo_pdo_assigned_date,
            pdo_accepted_date, pdo_resolution_date, pdo_nodal_remarks,
            pdo_complaint_status, pdo_last_modified_by, pdo_last_modified_at,
            issue_category, pdo_pdo_mobile_number, nodal_officer,
            nodal_officer_number, pdo_current_status, pdo_pdo_remark,
            pdo_before_image_path, pdo_before_image_captured_at,
            pdo_after_image_path, pdo_after_image_captured_at,
            pdo_eo_assigned, pdo_eo_number, pdo_eo_assigned_date,
            pdo_eo_verification_date, action_by, action_at
        )
        SELECT pdo_ticket_id, pdo_caller_number, pdo_agent_number,
            pdo_caller_name, pdo_taluka, pdo_gram_panchayat,
            pdo_complaint_remarks, pdo_creation_date, pdo_created_by,
            pdo_assigned_to_agent, pdo_pdo_assigned, pdo_pdo_assigned_date,
            pdo_accepted_date, pdo_resolution_date, pdo_nodal_remarks,
            pdo_complaint_status, pdo_last_modified_by, pdo_last_modified_at,
            issue_category, pdo_pdo_mobile_number, nodal_officer,
            nodal_officer_number, pdo_current_status, pdo_pdo_remark,
            pdo_before_image_path, pdo_before_image_captured_at,
            pdo_after_image_path, pdo_after_image_captured_at,
            pdo_eo_assigned, pdo_eo_number, pdo_eo_assigned_date,
            pdo_eo_verification_date, p_modified_by, NOW()
        FROM pdo_crm_data WHERE pdo_ticket_id = p_ticket_id;
    END IF;
END;;
DELIMITER ;
