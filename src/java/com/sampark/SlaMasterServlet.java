package com.sampark;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.json.JSONArray;
import org.json.JSONObject;

@WebServlet("/sla-master")
public class SlaMasterServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    // Existing status keys are retained for procedure compatibility. EO_REVIEW_PENDING
    // is displayed as EO review for non-RWS tickets and AEE review for RWS tickets.
    private static final String[] SLA_STATUS_NAMES = {
        "PDO_ACCEPTANCE_PENDING",
        "PDO_RESOLUTION_PENDING",
        "EO_REVIEW_PENDING",
        "CEO_REVIEW_PENDING"
    };

    private void setAccessControlHeaders(HttpServletResponse resp) {
        resp.setHeader("Access-Control-Allow-Origin", "*");
        resp.setHeader("Access-Control-Allow-Methods", "*");
        resp.setHeader("Access-Control-Allow-Headers", "*");
    }

    @Override
    protected void doOptions(HttpServletRequest req, HttpServletResponse resp) {
        setAccessControlHeaders(resp);
    }

    private JSONObject runQuery(Connection conn, String sql, String... params) throws Exception {
        PreparedStatement stmt = conn.prepareStatement(sql);
        for (int i = 0; i < params.length; i++) {
            stmt.setString(i + 1, params[i]);
        }
        ResultSet rs = stmt.executeQuery();
        ResultSetMetaData md = rs.getMetaData();

        JSONArray cols = new JSONArray();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            cols.put(md.getColumnLabel(i));
        }

        JSONArray rows = new JSONArray();
        while (rs.next()) {
            JSONArray row = new JSONArray();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                String v = rs.getString(i);
                row.put(v == null ? "" : v);
            }
            rows.put(row);
        }
        rs.close();
        stmt.close();

        JSONObject result = new JSONObject();
        result.put("columns", cols);
        result.put("rows", rows);
        return result;
    }

    private JSONObject handleList(Connection conn) throws Exception {
        StringBuilder statusList = new StringBuilder();
        for (int i = 0; i < SLA_STATUS_NAMES.length; i++) {
            if (i > 0) {
                statusList.append(",");
            }
            statusList.append("'").append(SLA_STATUS_NAMES[i]).append("'");
        }

        String sql
                = "SELECT id AS `Id`, status AS `Status`, days AS `Days` "
                + "FROM pdo_status WHERE status IN (" + statusList + ") "
                + "ORDER BY FIELD(status, 'PDO_ACCEPTANCE_PENDING', "
                + "'PDO_RESOLUTION_PENDING', 'EO_REVIEW_PENDING', 'CEO_REVIEW_PENDING')";

        JSONObject json = new JSONObject();
        json.put("success", true);
        json.put("result", runQuery(conn, sql));
        return json;
    }

    private JSONObject handleHistory(Connection conn, String statusId) throws Exception {
        String sql
                = "SELECT DATE_FORMAT(action_at, '%Y-%m-%d %H:%i:%s') AS `Changed At`, "
                + "action_by AS `Changed By`, days AS `Days` "
                + "FROM pdo_status_history WHERE status_id = ? "
                + "ORDER BY action_at DESC, id DESC";

        JSONObject json = new JSONObject();
        json.put("success", true);
        json.put("result", runQuery(conn, sql, statusId));
        return json;
    }

    private JSONObject handleUpdate(Connection conn, JSONObject req) throws Exception {
        String statusId = req.optString("statusId", "");
        String daysStr = req.optString("days", "");
        String modifiedBy = req.optString("username", "test");

        if (statusId.isEmpty() || daysStr.isEmpty()) {
            JSONObject json = new JSONObject();
            json.put("success", false);
            json.put("result", "statusId and days are required");
            return json;
        }

        int days;
        try {
            days = Integer.parseInt(daysStr);
            if (days <= 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException nfe) {
            JSONObject json = new JSONObject();
            json.put("success", false);
            json.put("result", "days must be a positive number");
            return json;
        }

        // 1) snapshot current row into history, BEFORE overwriting it
        String historySql
                = "INSERT INTO pdo_status_history (status_id, status, days, action_by, action_at) "
                + "SELECT id, status, days, ?, NOW() FROM pdo_status WHERE id = ?";

        PreparedStatement histStmt = conn.prepareStatement(historySql);
        histStmt.setString(1, modifiedBy);
        histStmt.setString(2, statusId);
        int histRows = histStmt.executeUpdate();
        histStmt.close();

        if (histRows == 0) {
            JSONObject json = new JSONObject();
            json.put("success", false);
            json.put("result", "Status not found");
            return json;
        }

        // 2) apply the update — status name is never touched
        String updateSql = "UPDATE pdo_status SET days = ? WHERE id = ?";
        PreparedStatement updStmt = conn.prepareStatement(updateSql);
        updStmt.setInt(1, days);
        updStmt.setString(2, statusId);
        updStmt.executeUpdate();
        updStmt.close();

        JSONObject json = new JSONObject();
        json.put("success", true);
        json.put("result", "Updated successfully");
        return json;
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        setAccessControlHeaders(response);
        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");

        PrintWriter out = response.getWriter();
        JSONObject json = new JSONObject();
        Connection conn = null;

        try {
            StringBuilder sb = new StringBuilder();
            BufferedReader reader = request.getReader();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            JSONObject req = new JSONObject(sb.toString());
            String action = req.optString("action", "");

            conn = Config.getConnection();

            if ("list".equals(action)) {
                json = handleList(conn);
            } else if ("history".equals(action)) {
                json = handleHistory(conn, req.optString("statusId", ""));
            } else if ("update".equals(action)) {
                json = handleUpdate(conn, req);
            } else {
                json.put("success", false);
                json.put("result", "Unknown action: " + action);
            }

        } catch (Exception e) {
            json.put("success", false);
            json.put("result", e.getMessage());
            Config.log("ERROR ON /sla-master: " + Config.getStackTrace(e));
        } finally {
            if (conn != null) {
                try {
                    conn.close();
                } catch (Exception ignored) {
                }
            }
        }

        out.print(json.toString());
    }
}
