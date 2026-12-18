package com.sampark;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

final class MobileComplaintWorkflow {
    static final String CLOSED = "CLOSED_BY_PDO";
    static final String REWORK = "PDO_REWORK_PENDING";
    static final String REVIEW = "EO_REVIEW_PENDING";
    static final String APPROVED = "APPROVED_AND_CLOSED";

    private MobileComplaintWorkflow() {}

    static boolean applies(Connection conn, String ticketId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT 1 FROM pdo_citizen_routing_reference WHERE ticket_id = ? AND recipient_role = 'EO'")) {
            stmt.setString(1, ticketId);
            try (ResultSet rows = stmt.executeQuery()) {
                return rows.next();
            }
        }
    }

    static void snapshot(Connection conn, String ticketId, String actor) throws SQLException {
        String columns = "pdo_ticket_id,pdo_caller_number,pdo_agent_number,pdo_caller_name,"
                + "pdo_taluka,pdo_gram_panchayat,pdo_complaint_remarks,pdo_creation_date,pdo_created_by,"
                + "pdo_assigned_to_agent,pdo_pdo_assigned,pdo_pdo_assigned_date,pdo_accepted_date,"
                + "pdo_resolution_date,pdo_agent_assigned_date,pdo_nodal_remarks,pdo_complaint_status,"
                + "pdo_last_modified_by,pdo_last_modified_at,issue_category,pdo_pdo_mobile_number,"
                + "pdo_file_paths,nodal_officer,nodal_officer_number,nodal_officer_date,pdo_current_status,"
                + "pdo_pdo_remark,pdo_before_image_path,pdo_before_image_captured_at,"
                + "pdo_before_image_path_2,pdo_before_image_captured_at_2,pdo_after_image_path,"
                + "pdo_after_image_captured_at,pdo_after_image_path_2,pdo_after_image_captured_at_2,"
                + "pdo_verified_by_nodal,pdo_eo_verification_date,pdo_eo_remarks,pdo_eo_assigned,"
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

    static String complete(Connection conn, String ticketId, String actor, String remarks,
            String afterPath, boolean rework) throws SQLException {
        String next = rework ? REVIEW : CLOSED;
        String suffix = rework ? "_2" : "";
        String prior = rework ? REWORK : "PDO_RESOLUTION_PENDING";
        String sql = "UPDATE pdo_crm_data SET pdo_current_status=?,pdo_complaint_status=?,"
                + "pdo_pdo_remark=?,pdo_resolution_date=NOW(),pdo_last_modified_at=NOW(),pdo_last_modified_by=?"
                + (rework ? ",pdo_eo_assigned_date=NOW()" : "")
                + (afterPath.isEmpty() ? "" : ",pdo_after_image_path" + suffix
                        + "=?,pdo_after_image_captured_at" + suffix + "=NOW()")
                + " WHERE pdo_ticket_id=? AND pdo_current_status=? AND pdo_pdo_mobile_number=?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, next);
            stmt.setString(2, rework ? "Resolved_Reworked" : "Closed by PDO");
            stmt.setString(3, remarks);
            stmt.setString(4, actor);
            int index = 5;
            if (!afterPath.isEmpty()) stmt.setString(index++, afterPath);
            stmt.setString(index++, ticketId);
            stmt.setString(index++, prior);
            stmt.setString(index, actor);
            if (stmt.executeUpdate() != 1) throw new IllegalStateException("Ticket is not awaiting work from this PDO.");
        }
        snapshot(conn, ticketId, actor);
        return next;
    }

    static boolean reopen(Connection conn, String ticketId, long citizenId, String actor) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "UPDATE pdo_crm_data SET pdo_current_status=?,pdo_complaint_status='Reopened by Citizen',"
                + "pdo_resolution_date=NULL,pdo_last_modified_by=?,pdo_last_modified_at=NOW()"
                + " WHERE pdo_ticket_id=? AND pdo_citizen_account_id=? AND pdo_current_status=?"
                + " AND pdo_submission_source='CITIZEN' AND COALESCE(pdo_pdo_mobile_number,'')<>''")) {
            stmt.setString(1, REWORK);
            stmt.setString(2, actor);
            stmt.setString(3, ticketId);
            stmt.setLong(4, citizenId);
            stmt.setString(5, CLOSED);
            if (stmt.executeUpdate() != 1) return false;
        }
        snapshot(conn, ticketId, actor);
        TicketAudit.record(conn, ticketId, "CITIZEN_REOPENED", actor, CLOSED, REWORK, null, null);
        return true;
    }

    static String review(Connection conn, String ticketId, String actor, String remarks,
            boolean approve) throws SQLException {
        String next = approve ? APPROVED : REWORK;
        String sql = "UPDATE pdo_crm_data SET pdo_current_status=?,pdo_complaint_status=?,"
                + "pdo_eo_remarks=?,pdo_eo_verification_date=NOW(),pdo_last_modified_at=NOW(),pdo_last_modified_by=?"
                + (approve ? "" : ",pdo_resolution_date=NULL,pdo_eo_reject_count=LEAST(255,COALESCE(pdo_eo_reject_count,0)+1)"
                        + ",pdo_before_image_path_2=NULL,pdo_before_image_captured_at_2=NULL"
                        + ",pdo_after_image_path_2=NULL,pdo_after_image_captured_at_2=NULL")
                + " WHERE pdo_ticket_id=? AND pdo_current_status=? AND pdo_eo_number=?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, next);
            stmt.setString(2, approve ? "Closed" : "Rejected by EO");
            stmt.setString(3, remarks);
            stmt.setString(4, actor);
            stmt.setString(5, ticketId);
            stmt.setString(6, REVIEW);
            stmt.setString(7, actor);
            if (stmt.executeUpdate() != 1) throw new IllegalStateException("Ticket is not awaiting review from this EO.");
        }
        snapshot(conn, ticketId, actor);
        TicketAudit.record(conn, ticketId, approve ? "EO_APPROVED" : "EO_REJECTED", actor, REVIEW, next, null, null);
        return approve ? "Ticket approved and closed" : "Ticket returned to the same PDO";
    }
}
