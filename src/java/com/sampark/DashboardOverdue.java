package com.sampark;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;

final class DashboardOverdue {
    private static final int BATCH_SIZE = 500;

    private DashboardOverdue() {}

    static void applyWorkflow(Connection conn, JSONArray columns, JSONArray rows,
            String procedure, boolean includeReview)
            throws SQLException {
        int ticketColumn = -1;
        int overdueColumn = -1;
        int stageColumn = -1;
        int statusColumn = -1;
        boolean field = "sp_data_pdo_rtm".equalsIgnoreCase(procedure);
        for (int i = 0; i < columns.length(); i++) {
            if ("Ticket ID".equals(columns.getString(i))) ticketColumn = i;
            if ("Overdue".equals(columns.getString(i))) overdueColumn = i;
            if ("Ticket Stage".equals(columns.getString(i))) stageColumn = i;
            if ("Current Status".equals(columns.getString(i).trim())) statusColumn = i;
        }
        if (ticketColumn < 0 || overdueColumn < 0 || stageColumn < 0) return;
        if (statusColumn < 0) {
            statusColumn = columns.length();
            columns.put("Current Status ");
        }

        // Use only tickets returned by the role's existing dashboard query.
        Map<String, JSONArray> candidates = new LinkedHashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            if (row.length() <= statusColumn) row.put(statusColumn, row.getString(stageColumn));
            candidates.put(row.getString(ticketColumn), row);
        }

        List<String> tickets = new ArrayList<>(candidates.keySet());
        for (int start = 0; start < tickets.size(); start += BATCH_SIZE) {
            List<String> batch = tickets.subList(start, Math.min(start + BATCH_SIZE, tickets.size()));
            String placeholders = String.join(",", Collections.nCopies(batch.size(), "?"));
            // The old field procedure infers closure from a resolution date. That date
            // also exists on rejected tickets and on rework awaiting review.
            String sql = "SELECT t.pdo_ticket_id,t.pdo_current_status,t.pdo_complaint_status, "
                    + "EXISTS (SELECT 1 FROM pdo_citizen_routing_reference r WHERE "
                    + "r.ticket_id=t.pdo_ticket_id AND r.recipient_role IN ('EO','AEE')), "
                    + "TIMESTAMPDIFF(HOUR, CASE "
                    + "WHEN t.pdo_current_status = 'PDO_ACCEPTANCE_PENDING' AND t.pdo_accepted_date IS NULL "
                    + "THEN t.pdo_pdo_assigned_date "
                    + "WHEN t.pdo_current_status IN ('PDO_RESOLUTION_PENDING','PDO_IN_PROCESS') "
                    + "AND t.pdo_resolution_date IS NULL "
                    + "THEN t.pdo_accepted_date "
                    + "WHEN ? AND t.pdo_current_status = 'EO_REVIEW_PENDING' THEN t.pdo_eo_assigned_date "
                    + "END, NOW()) >= s.days * 24 FROM pdo_crm_data t "
                    + "LEFT JOIN pdo_status s ON s.status = CASE WHEN t.pdo_current_status='PDO_IN_PROCESS' "
                    + "THEN 'PDO_RESOLUTION_PENDING' ELSE t.pdo_current_status END "
                    + "WHERE t.pdo_ticket_id IN (" + placeholders + ")";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setBoolean(1, includeReview);
                for (int i = 0; i < batch.size(); i++) stmt.setString(i + 2, batch.get(i));
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        JSONArray row = candidates.get(rs.getString(1));
                        if (row == null) continue;
                        String status = rs.getString(2);
                        if (rs.getBoolean(4)) {
                            String stage = dashboardStage(status, rs.getString(3), field, row.getString(stageColumn));
                            row.put(stageColumn, stage);
                            row.put(statusColumn, field ? stage : status);
                        }
                        if (MobileComplaintWorkflow.NOT_APPLICABLE.equals(status)
                                || MobileComplaintWorkflow.CLOSED.equals(status)
                                || MobileComplaintWorkflow.APPROVED.equals(status)
                                || "CEO_ACTION_TAKEN".equals(status)) {
                            row.put(overdueColumn, "No");
                        } else if (rs.getBoolean(5)) {
                            row.put(overdueColumn, "Yes");
                        }
                    }
                }
            }
        }
    }

    private static String dashboardStage(String status, String description, boolean field, String fallback) {
        if (MobileComplaintWorkflow.ACCEPTED.equals(status)) return "Accepted";
        if (MobileComplaintWorkflow.IN_PROCESS.equals(status)) return "In Process";
        if (MobileComplaintWorkflow.NOT_APPLICABLE.equals(status)) return "Not Applicable";
        if (MobileComplaintWorkflow.CLOSED.equals(status)) return "Resolved";
        if (!field) return fallback;
        if (MobileComplaintWorkflow.RECEIVED.equals(status)) return "Received";
        if (MobileComplaintWorkflow.REVIEW.equals(status)) return "Under Review";
        if (MobileComplaintWorkflow.REWORK.equals(status)) {
            return "Reopened by Citizen".equals(description) ? "Reopened by Citizen" : "Rejected by EO";
        }
        if (MobileComplaintWorkflow.APPROVED.equals(status) || "CEO_ACTION_TAKEN".equals(status)) return "Resolved";
        return fallback;
    }
}
