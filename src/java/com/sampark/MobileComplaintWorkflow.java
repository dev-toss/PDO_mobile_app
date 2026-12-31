package com.sampark;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

final class MobileComplaintWorkflow {
    static final String RECEIVED = "PDO_ACCEPTANCE_PENDING";
    static final String ACCEPTED = "PDO_RESOLUTION_PENDING";
    static final String IN_PROCESS = "PDO_IN_PROCESS";
    static final String NOT_APPLICABLE = "NOT_APPLICABLE";
    static final String CLOSED = "CLOSED_BY_PDO";
    static final String REWORK = "PDO_REWORK_PENDING";
    static final String REVIEW = "EO_REVIEW_PENDING";
    static final String APPROVED = "APPROVED_AND_CLOSED";

    // Use the same database clock and eligibility rules for history and the atomic update.
    static final String CAN_REOPEN_SQL =
            "c.pdo_current_status='" + CLOSED + "' AND c.pdo_submission_source='CITIZEN'"
            + " AND COALESCE(c.pdo_pdo_mobile_number,'')<>''"
            + " AND c.pdo_resolution_date <= NOW()"
            + " AND c.pdo_resolution_date > TIMESTAMPADD(DAY,-7,NOW())"
            + " AND NOT EXISTS (SELECT 1 FROM pdo_ticket_audit a"
            // Match the audit key's collation without wrapping its indexed column.
            + " WHERE a.ticket_id=c.pdo_ticket_id COLLATE utf8mb4_general_ci"
            + " AND a.action_type='CITIZEN_REOPENED')";

    private MobileComplaintWorkflow() {}

    static boolean applies(Connection conn, String ticketId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT 1 FROM pdo_citizen_routing_reference "
                + "WHERE ticket_id = ? AND recipient_role IN ('EO','AEE','AD-NREGA','AD-PR')")) {
            stmt.setString(1, ticketId);
            try (ResultSet rows = stmt.executeQuery()) {
                return rows.next();
            }
        }
    }

    static boolean canWorkTicket(Connection conn, String ticketId, String role, String mobile)
            throws SQLException {
        if (ticketId == null || role == null || mobile == null) return false;
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT issue_category, pdo_pdo_mobile_number FROM pdo_crm_data "
                + "WHERE pdo_ticket_id = ?")) {
            stmt.setString(1, ticketId);
            try (ResultSet rows = stmt.executeQuery()) {
                if (!rows.next()) return false;
                String category = rows.getString("issue_category");
                String assignedMobile = rows.getString("pdo_pdo_mobile_number");
                boolean allowedRole = isWaterCategory(category)
                        ? ("AE".equals(role) || "JE".equals(role))
                        : "PDO".equals(role);
                return allowedRole && mobile.equals(assignedMobile);
            }
        }
    }

    static boolean canReviewTicket(Connection conn, String ticketId, String role, String mobile)
            throws SQLException {
        if (ticketId == null || role == null || mobile == null) return false;
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT issue_category, pdo_eo_number FROM pdo_crm_data WHERE pdo_ticket_id = ?")) {
            stmt.setString(1, ticketId);
            try (ResultSet rows = stmt.executeQuery()) {
                if (!rows.next()) return false;
                String category = rows.getString("issue_category");
                String assignedMobile = rows.getString("pdo_eo_number");
                String expectedRole = reviewerRoleForCategory(category);
                boolean allowedRole = expectedRole.equals(role);
                return allowedRole && mobile.equals(assignedMobile);
            }
        }
    }

    // Match the category rule in the direct routing procedure.
    private static boolean isWaterCategory(String category) {
        return category != null && category.toLowerCase(java.util.Locale.ROOT).contains("rural drinking water");
    }

    static boolean canViewScopedCategory(String role, String category) {
        if (category == null || category.trim().isEmpty()) return false;
        if (OfficerRoles.isNonWaterMonitor(role)) return !isWaterCategory(category);
        return ("EE".equalsIgnoreCase(role) || "AEE".equalsIgnoreCase(role)) && isWaterCategory(category);
    }

    static boolean canViewScopedTicket(Connection conn, String role, String ticketId) throws SQLException {
        if (ticketId == null || ticketId.trim().isEmpty()) return false;
        try (PreparedStatement statement = conn.prepareStatement(
                "SELECT issue_category FROM pdo_crm_data WHERE pdo_ticket_id = ?")) {
            statement.setString(1, ticketId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() && canViewScopedCategory(role, rows.getString(1));
            }
        }
    }

    static String reviewerRoleForCategory(String category) {
        String value = category == null ? "" : category.trim().toLowerCase(java.util.Locale.ROOT);
        if (isWaterCategory(value)) return "AEE";
        if (value.equals("v-b gram (narega)") || value.equals("vb gram g")) return "AD-NREGA";
        if (value.equals("rural sanitation")) return "AD-PR";
        return "EO";
    }

    static boolean usesTalukReviewer(String category) {
        String role = reviewerRoleForCategory(category);
        return "AD-NREGA".equals(role) || "AD-PR".equals(role);
    }

    static void validateTalukReviewer(Connection conn, String category, String taluk)
            throws SQLException {
        if (!usesTalukReviewer(category)) return;
        String role = reviewerRoleForCategory(category);
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT 1 FROM pdo_taluk_reviewing_officer "
                + "WHERE reviewer_role=? AND LOWER(TRIM(taluk))=LOWER(TRIM(?)) "
                + "AND enabled='1' AND mobile_number REGEXP '^[0-9]{10}$'")) {
            stmt.setString(1, role);
            stmt.setString(2, taluk);
            try (ResultSet rows = stmt.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalStateException("No " + role
                            + " reviewer mapping exists for Taluk " + taluk + ".");
                }
            }
        }
    }

    static void applyTalukReviewer(Connection conn, String ticketId, String category, String taluk)
            throws SQLException {
        if (!usesTalukReviewer(category)) return;
        String role = reviewerRoleForCategory(category);
        String name;
        String mobile;
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT officer_name,mobile_number FROM pdo_taluk_reviewing_officer "
                + "WHERE reviewer_role=? AND LOWER(TRIM(taluk))=LOWER(TRIM(?)) "
                + "AND enabled='1' LIMIT 1")) {
            stmt.setString(1, role);
            stmt.setString(2, taluk);
            try (ResultSet rows = stmt.executeQuery()) {
                if (!rows.next()) throw new IllegalStateException("Reviewer mapping disappeared.");
                name = rows.getString(1);
                mobile = rows.getString(2);
            }
        }
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE pdo_crm_data SET pdo_eo_assigned=?,pdo_eo_number=?,"
                + "pdo_eo_assigned_date=NOW(),pdo_last_modified_at=NOW() "
                + "WHERE pdo_ticket_id=?")) {
            stmt.setString(1, name);
            stmt.setString(2, mobile);
            stmt.setString(3, ticketId);
            if (stmt.executeUpdate() != 1) throw new SQLException("Ticket reviewer update failed.");
        }
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE pdo_crm_history SET pdo_eo_assigned=?,pdo_eo_number=?,"
                + "pdo_eo_assigned_date=NOW() WHERE pdo_ticket_id=? "
                + "ORDER BY id DESC LIMIT 1")) {
            stmt.setString(1, name);
            stmt.setString(2, mobile);
            stmt.setString(3, ticketId);
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = conn.prepareStatement(
                "DELETE FROM pdo_citizen_routing_reference "
                + "WHERE ticket_id=? AND recipient_role IN ('EO','AEE','AD-NREGA','AD-PR')")) {
            stmt.setString(1, ticketId);
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO pdo_citizen_routing_reference "
                + "(ticket_id,recipient_role,recipient_number) VALUES (?,?,?)")) {
            stmt.setString(1, ticketId);
            stmt.setString(2, role);
            stmt.setString(3, mobile);
            stmt.executeUpdate();
        }
        TicketAudit.record(conn, ticketId, role + "_REFERENCED", "System",
                RECEIVED, RECEIVED, null, null);
    }

    static void snapshot(Connection conn, String ticketId, String actor) throws SQLException {
        String columns = "pdo_ticket_id,pdo_caller_number,pdo_agent_number,pdo_caller_name,"
                + "pdo_taluka,pdo_gram_panchayat,pdo_complaint_remarks,pdo_creation_date,pdo_created_by,"
                + "pdo_assigned_to_agent,pdo_pdo_assigned,pdo_pdo_assigned_date,pdo_accepted_date,"
                + "pdo_resolution_date,pdo_agent_assigned_date,pdo_complaint_status,"
                + "pdo_last_modified_by,pdo_last_modified_at,issue_category,pdo_pdo_mobile_number,"
                + "pdo_file_paths,pdo_current_status,"
                + "pdo_pdo_remark,pdo_before_image_path,pdo_before_image_captured_at,"
                + "pdo_before_image_path_2,pdo_before_image_captured_at_2,pdo_after_image_path,"
                + "pdo_after_image_captured_at,pdo_after_image_path_2,pdo_after_image_captured_at_2,"
                + "pdo_eo_verification_date,pdo_eo_remarks,pdo_eo_assigned,"
                + "pdo_eo_number,pdo_eo_assigned_date,pdo_eo_reject_count,pdo_ceo_remarks,"
                + "pdo_ceo_file_path,pdo_ceo_action_date";
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO pdo_crm_history (" + columns + ",action_by,action_at) "
                + "SELECT " + columns.replace("pdo_complaint_remarks", "COALESCE(pdo_complaint_remarks,'')")
                + ",?,NOW() FROM pdo_crm_data WHERE pdo_ticket_id=?")) {
            stmt.setString(1, actor);
            stmt.setString(2, ticketId);
            if (stmt.executeUpdate() != 1) throw new SQLException("Could not save complaint history");
        }
    }

    static String nextStatus(String prior, String choice) {
        if ((ACCEPTED.equals(prior) || IN_PROCESS.equals(prior))
                && "In Process".equals(choice)) return IN_PROCESS;
        if ((ACCEPTED.equals(prior) || IN_PROCESS.equals(prior))
                && "Not Applicable".equals(choice)) return NOT_APPLICABLE;
        if ((ACCEPTED.equals(prior) || IN_PROCESS.equals(prior))
                && "Resolved".equals(choice)) return CLOSED;
        if (REWORK.equals(prior) && "Resolved_Reworked".equals(choice)) return REVIEW;
        throw new IllegalStateException("This update is not allowed at the current stage. Refresh the ticket.");
    }

    static void update(Connection conn, String ticketId, String actor, String prior, String choice,
            String remarks, String beforePath, String afterPath) throws SQLException {
        String next = nextStatus(prior, choice);
        if (remarks.trim().isEmpty() || remarks.length() > 500) {
            throw new IllegalArgumentException(NOT_APPLICABLE.equals(next)
                    ? "Enter a reason for Not Applicable (up to 500 characters)."
                    : "Enter remarks (up to 500 characters).");
        }
        boolean rework = REVIEW.equals(next);
        boolean progress = IN_PROCESS.equals(next);
        if (progress && !afterPath.isEmpty()) {
            throw new IllegalArgumentException("After photos are for final updates only.");
        }
        String suffix = rework ? "_2" : "";
        String sql = "UPDATE pdo_crm_data SET pdo_current_status=?,pdo_complaint_status=?,"
                + "pdo_pdo_remark=?,pdo_last_modified_at=NOW(),pdo_last_modified_by=?"
                + (progress ? "" : ",pdo_resolution_date=NOW()")
                + (rework ? ",pdo_eo_assigned_date=NOW()" : "")
                + (beforePath.isEmpty() ? "" : ",pdo_before_image_path" + suffix
                        + "=?,pdo_before_image_captured_at" + suffix + "=NOW()")
                + (afterPath.isEmpty() ? "" : ",pdo_after_image_path" + suffix
                        + "=?,pdo_after_image_captured_at" + suffix + "=NOW()")
                + " WHERE pdo_ticket_id=? AND pdo_current_status=? AND pdo_pdo_mobile_number=?"
                + (rework ? "" : " AND pdo_accepted_date IS NOT NULL AND pdo_resolution_date IS NULL");
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, next);
            stmt.setString(2, CLOSED.equals(next) ? "Closed by PDO" : choice);
            stmt.setString(3, remarks);
            stmt.setString(4, actor);
            int index = 5;
            if (!beforePath.isEmpty()) stmt.setString(index++, beforePath);
            if (!afterPath.isEmpty()) stmt.setString(index++, afterPath);
            stmt.setString(index++, ticketId);
            stmt.setString(index++, prior);
            stmt.setString(index, actor);
            if (stmt.executeUpdate() != 1) throw new IllegalStateException("Ticket is not awaiting work from the assigned officer.");
        }
        snapshot(conn, ticketId, actor);
        if (!beforePath.isEmpty()) TicketAudit.record(conn, ticketId, "BEFORE_PHOTO_UPLOADED",
                actor, prior, prior, "BEFORE", beforePath);
        if (!afterPath.isEmpty()) TicketAudit.record(conn, ticketId, "AFTER_PHOTO_UPLOADED",
                actor, prior, prior, "AFTER", afterPath);
        String event = progress ? "PDO_IN_PROCESS" : rework ? "PDO_REWORK_SUBMITTED"
                : NOT_APPLICABLE.equals(next) ? "PDO_NOT_APPLICABLE" : "PDO_CLOSED";
        TicketAudit.record(conn, ticketId, event, actor, prior, next, null, null);
    }

    static boolean reopen(Connection conn, String ticketId, long citizenId, String actor) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE pdo_crm_data c SET pdo_current_status=?,pdo_complaint_status='Reopened by Citizen',"
                + "pdo_resolution_date=NULL,pdo_last_modified_by=?,pdo_last_modified_at=NOW()"
                + " WHERE c.pdo_ticket_id=? AND c.pdo_citizen_account_id=? AND " + CAN_REOPEN_SQL)) {
            stmt.setString(1, REWORK);
            stmt.setString(2, actor);
            stmt.setString(3, ticketId);
            stmt.setLong(4, citizenId);
            if (stmt.executeUpdate() != 1) return false;
        }
        snapshot(conn, ticketId, actor);
        TicketAudit.record(conn, ticketId, "CITIZEN_REOPENED", actor, CLOSED, REWORK, null, null);
        return true;
    }

    static String review(Connection conn, String ticketId, String actor, String remarks,
            boolean approve, String reviewerRole) throws SQLException {
        String next = approve ? APPROVED : REWORK;
        String decisionStatus = approve ? ("EO".equals(reviewerRole) ? "Closed"
                : "Approved by " + reviewerRole)
                : "Rejected by " + reviewerRole;
        String auditAction = approve ? reviewerRole + "_APPROVED" : reviewerRole + "_REJECTED";
        String sql = "UPDATE pdo_crm_data SET pdo_current_status=?,pdo_complaint_status=?,"
                + "pdo_eo_remarks=?,pdo_eo_verification_date=NOW(),pdo_last_modified_at=NOW(),pdo_last_modified_by=?"
                + (approve ? "" : ",pdo_resolution_date=NULL,pdo_eo_reject_count=LEAST(255,COALESCE(pdo_eo_reject_count,0)+1)"
                        + ",pdo_before_image_path_2=NULL,pdo_before_image_captured_at_2=NULL"
                        + ",pdo_after_image_path_2=NULL,pdo_after_image_captured_at_2=NULL")
                + " WHERE pdo_ticket_id=? AND pdo_current_status=? AND pdo_eo_number=?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, next);
            stmt.setString(2, decisionStatus);
            stmt.setString(3, remarks);
            stmt.setString(4, actor);
            stmt.setString(5, ticketId);
            stmt.setString(6, REVIEW);
            stmt.setString(7, actor);
            if (stmt.executeUpdate() != 1) throw new IllegalStateException("Ticket is not awaiting review from the assigned reviewer.");
        }
        snapshot(conn, ticketId, actor);
        TicketAudit.record(conn, ticketId, auditAction, actor, REVIEW, next, null, null);
        return approve ? "Ticket approved by " + reviewerRole + " and closed"
                : "Ticket returned to the assigned officer by " + reviewerRole;
    }
}
