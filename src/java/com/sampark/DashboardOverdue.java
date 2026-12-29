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

    static void includeUpstream(Connection conn, JSONArray columns, JSONArray rows, boolean includeReview)
            throws SQLException {
        int ticketColumn = -1;
        int overdueColumn = -1;
        for (int i = 0; i < columns.length(); i++) {
            if ("Ticket ID".equals(columns.getString(i))) ticketColumn = i;
            if ("Overdue".equals(columns.getString(i))) overdueColumn = i;
        }
        if (ticketColumn < 0 || overdueColumn < 0) return;

        // Use only tickets returned by the role's existing dashboard query.
        Map<String, JSONArray> candidates = new LinkedHashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            if (!"Yes".equalsIgnoreCase(row.getString(overdueColumn))) {
                candidates.put(row.getString(ticketColumn), row);
            }
        }

        List<String> tickets = new ArrayList<>(candidates.keySet());
        for (int start = 0; start < tickets.size(); start += BATCH_SIZE) {
            List<String> batch = tickets.subList(start, Math.min(start + BATCH_SIZE, tickets.size()));
            String placeholders = String.join(",", Collections.nCopies(batch.size(), "?"));
            String sql = "SELECT t.pdo_ticket_id FROM pdo_crm_data t "
                    + "JOIN pdo_status s ON s.status = t.pdo_current_status "
                    + "WHERE t.pdo_ticket_id IN (" + placeholders + ") "
                    + "AND TIMESTAMPDIFF(HOUR, CASE "
                    + "WHEN t.pdo_current_status = 'PDO_ACCEPTANCE_PENDING' AND t.pdo_accepted_date IS NULL "
                    + "THEN t.pdo_pdo_assigned_date "
                    + "WHEN t.pdo_current_status = 'PDO_RESOLUTION_PENDING' AND t.pdo_resolution_date IS NULL "
                    + "THEN t.pdo_accepted_date "
                    + "WHEN ? AND t.pdo_current_status = 'EO_REVIEW_PENDING' THEN t.pdo_eo_assigned_date "
                    + "END, NOW()) >= s.days * 24";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                for (int i = 0; i < batch.size(); i++) stmt.setString(i + 1, batch.get(i));
                stmt.setBoolean(batch.size() + 1, includeReview);
                try (ResultSet overdue = stmt.executeQuery()) {
                    while (overdue.next()) {
                        candidates.get(overdue.getString(1)).put(overdueColumn, "Yes");
                    }
                }
            }
        }
    }
}
