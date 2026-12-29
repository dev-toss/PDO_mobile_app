-- Stage 5: route only Rural Drinking Water citizen complaints to the mapped AE/JE.
-- Non-RWS categories retain the existing Citizen -> PDO -> EO/CEO route.
-- Apply this after the current direct-routing and nodal-removal migrations.
USE KARNATAKA_PDO_MOBILE;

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
    DECLARE v_assignee_name VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_assignee_number VARCHAR(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_reviewer_name VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_reviewer_number VARCHAR(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_rws_designation VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE v_mapping_count INT DEFAULT 0;
    DECLARE v_category_count INT DEFAULT 0;
    DECLARE v_account_count INT DEFAULT 0;
    DECLARE v_is_rws TINYINT DEFAULT 0;
    DECLARE v_assignee_role VARCHAR(3) DEFAULT 'PDO';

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

    SET v_is_rws = LOWER(TRIM(p_category)) LIKE '%rural drinking water%';

    IF v_is_rws = 1 THEN
        SELECT COUNT(*), MIN(rws_engineer_name), MIN(rws_engineer_phone),
               MIN(rws_engineer_designation), MIN(rws_aee_name), MIN(rws_aee_phone)
          INTO v_mapping_count, v_assignee_name, v_assignee_number,
               v_rws_designation, v_reviewer_name, v_reviewer_number
          FROM pdo_village_data_new
         WHERE pdo_taluka = p_taluka
           AND pdo_gram_panchayat = p_gram_panchayat
           AND pdo_enabled = '1';

        IF v_mapping_count <> 1
           OR COALESCE(TRIM(v_assignee_name), '') = ''
           OR COALESCE(TRIM(v_assignee_number), '') NOT REGEXP '^[0-9]{10}$'
           OR COALESCE(TRIM(v_reviewer_name), '') = ''
           OR COALESCE(TRIM(v_reviewer_number), '') NOT REGEXP '^[0-9]{10}$'
           OR COALESCE(TRIM(v_rws_designation), '') = '' THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'RWS mapping is missing a valid AE/JE or AEE';
        END IF;

        IF UPPER(TRIM(v_rws_designation)) LIKE '%JUNIOR%'
           OR UPPER(TRIM(v_rws_designation)) = 'JE' THEN
            SET v_assignee_role = 'JE';
        ELSE
            SET v_assignee_role = 'AE';
        END IF;
    ELSE
        SELECT COUNT(*), MIN(pdo_pdo_officer), MIN(pdo_pdo_no1),
               MIN(pdo_eo_officer), MIN(pdo_eo_no1)
          INTO v_mapping_count, v_assignee_name, v_assignee_number,
               v_reviewer_name, v_reviewer_number
          FROM pdo_village_data_new
         WHERE pdo_taluka = p_taluka
           AND pdo_gram_panchayat = p_gram_panchayat
           AND pdo_enabled = '1';

        IF v_mapping_count <> 1
           OR COALESCE(TRIM(v_assignee_name), '') = ''
           OR COALESCE(TRIM(v_assignee_number), '') = ''
           OR COALESCE(TRIM(v_reviewer_name), '') = ''
           OR COALESCE(TRIM(v_reviewer_number), '') = '' THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'Missing or ambiguous citizen officer mapping';
        END IF;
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
        pdo_ticket_id, pdo_caller_number, pdo_agent_number, pdo_caller_name,
        pdo_taluka, pdo_gram_panchayat, pdo_complaint_remarks, pdo_creation_date,
        pdo_created_by, pdo_assigned_to_agent, pdo_complaint_status,
        pdo_last_modified_by, pdo_last_modified_at, issue_category,
        pdo_pdo_assigned, pdo_pdo_mobile_number, pdo_pdo_assigned_date,
        pdo_eo_assigned, pdo_eo_number, pdo_eo_assigned_date,
        pdo_current_status, pdo_submission_source, pdo_citizen_token_hash,
        pdo_citizen_account_id
    ) VALUES (
        v_ticket_id, p_caller_number, '', p_caller_name,
        p_taluka, p_gram_panchayat, p_complaint_remarks, NOW(),
        'Citizen', '', 'Pending', 'Citizen', NOW(), p_category,
        v_assignee_name, v_assignee_number, NOW(),
        v_reviewer_name, v_reviewer_number, NOW(),
        'PDO_ACCEPTANCE_PENDING', 'CITIZEN', p_token_hash,
        p_citizen_account_id
    );

    INSERT INTO pdo_crm_history (
        pdo_ticket_id, pdo_caller_number, pdo_agent_number, pdo_caller_name,
        pdo_taluka, pdo_gram_panchayat, pdo_complaint_remarks, pdo_creation_date,
        pdo_created_by, pdo_assigned_to_agent, pdo_complaint_status,
        pdo_last_modified_by, pdo_last_modified_at, issue_category,
        pdo_pdo_assigned, pdo_pdo_mobile_number, pdo_pdo_assigned_date,
        pdo_eo_assigned, pdo_eo_number, pdo_eo_assigned_date,
        pdo_current_status, action_by, action_at
    )
    SELECT pdo_ticket_id, pdo_caller_number, pdo_agent_number, pdo_caller_name,
           pdo_taluka, pdo_gram_panchayat, COALESCE(pdo_complaint_remarks, ''),
           pdo_creation_date, pdo_created_by, pdo_assigned_to_agent,
           pdo_complaint_status, pdo_last_modified_by, pdo_last_modified_at,
           issue_category, pdo_pdo_assigned, pdo_pdo_mobile_number,
           pdo_pdo_assigned_date, pdo_eo_assigned, pdo_eo_number,
           pdo_eo_assigned_date, pdo_current_status, 'Citizen', NOW()
      FROM pdo_crm_data
     WHERE pdo_ticket_id = v_ticket_id;

    IF v_is_rws = 1 THEN
        INSERT INTO pdo_citizen_routing_reference
            (ticket_id, recipient_role, recipient_number)
        VALUES (v_ticket_id, 'AEE', v_reviewer_number),
               (v_ticket_id, 'EE', NULL);
        INSERT INTO pdo_ticket_audit
            (ticket_id, action_type, action_by, previous_status, new_status)
        VALUES (v_ticket_id, 'COMPLAINT_CREATED', p_caller_number, NULL,
                'PDO_ACCEPTANCE_PENDING'),
               (v_ticket_id, 'AE_JE_ASSIGNED', 'System',
                'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING'),
               (v_ticket_id, 'AEE_REFERENCED', 'System',
                'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING'),
               (v_ticket_id, 'EE_REFERENCED', 'System',
                'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING');
    ELSE
        INSERT INTO pdo_citizen_routing_reference
            (ticket_id, recipient_role, recipient_number)
        VALUES (v_ticket_id, 'EO', v_reviewer_number),
               (v_ticket_id, 'CEO', NULL);
        INSERT INTO pdo_ticket_audit
            (ticket_id, action_type, action_by, previous_status, new_status)
        VALUES (v_ticket_id, 'COMPLAINT_CREATED', p_caller_number, NULL,
                'PDO_ACCEPTANCE_PENDING'),
               (v_ticket_id, 'PDO_ASSIGNED', 'System',
                'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING'),
               (v_ticket_id, 'EO_REFERENCED', 'System',
                'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING'),
               (v_ticket_id, 'CEO_REFERENCED', 'System',
                'PDO_ACCEPTANCE_PENDING', 'PDO_ACCEPTANCE_PENDING');
    END IF;

    COMMIT;
    SELECT v_ticket_id AS ticket_id;
END;;
DELIMITER ;
