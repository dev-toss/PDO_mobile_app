-- Repair UTF-8 handling for PDO mobile status updates.
USE KARNATAKA_PDO_MOBILE;
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
DELIMITER ;;
DROP PROCEDURE IF EXISTS sp_pdo_mobile_data_update;;
CREATE PROCEDURE sp_pdo_mobile_data_update(
    IN p_ticket_id VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci, IN p_caller_number VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_agent_number VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci, IN p_caller_name VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_taluka VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci, IN p_gram_panchayat VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_complaint_remarks VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci, IN p_pdo_assigned VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_pdo_remarks VARCHAR(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci, IN p_complaint_status VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_modified_by VARCHAR(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci, IN p_category VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_mobile_number VARCHAR(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci, IN p_before_image_path VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci,
    IN p_after_image_path VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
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
