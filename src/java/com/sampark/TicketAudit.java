package com.sampark;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

final class TicketAudit {
    private TicketAudit() {}

    static String status(Connection connection, String ticketId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT pdo_current_status FROM pdo_crm_data WHERE pdo_ticket_id = ?")) {
            statement.setString(1, ticketId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? rows.getString(1) : "";
            }
        }
    }

    static void record(Connection connection, String ticketId, String action,
            String actor, String previousStatus, String newStatus,
            String mediaType, String mediaPath) throws SQLException {
        String sql = "INSERT INTO pdo_ticket_audit "
                + "(ticket_id, action_type, action_by, previous_status, new_status, media_type, media_path) "
                + "VALUES (?,?,?,?,?,?,?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, ticketId);
            statement.setString(2, action);
            statement.setString(3, actor);
            statement.setString(4, previousStatus);
            statement.setString(5, newStatus);
            statement.setString(6, mediaType);
            statement.setString(7, mediaPath);
            statement.executeUpdate();
        }
    }
}
