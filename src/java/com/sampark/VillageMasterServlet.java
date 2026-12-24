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

@WebServlet("/village-master")
public class VillageMasterServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private void setAccessControlHeaders(HttpServletResponse resp) {
        resp.setHeader("Access-Control-Allow-Origin", "*");
        resp.setHeader("Access-Control-Allow-Methods", "*");
        resp.setHeader("Access-Control-Allow-Headers", "*");
    }

    @Override
    protected void doOptions(HttpServletRequest req, HttpServletResponse resp) {
        setAccessControlHeaders(resp);
    }

    /**
     * Runs a SELECT and returns {columns:[...], rows:[[...],...]}
     */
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
        String sql
                = "SELECT pdo_gram_panchayat_code AS `GP Code`, "
                + "pdo_taluka AS `Taluka`, pdo_gram_panchayat AS `Gram Panchayat`, "
                + "pdo_pdo_officer AS `PDO Officer`, pdo_pdo_no1 AS `PDO No`, "
                + "pdo_eo_officer AS `EO Officer`, pdo_eo_no1 AS `EO No`, "
                + "CASE WHEN NULLIF(TRIM(rws_engineer_name), '') IS NULL THEN '' ELSE CONCAT(rws_engineer_name, ' (', CASE WHEN UPPER(rws_engineer_designation) LIKE '%JUNIOR%' OR UPPER(rws_engineer_designation) = 'JE' THEN 'JE' ELSE 'AE' END, ')') END AS `AE/JE Officer`, "
                + "rws_engineer_phone AS `AE/JE No`, rws_aee_name AS `AEE Officer`, "
                + "rws_aee_phone AS `AEE No`, rws_ee_name AS `EE Officer`, rws_ee_phone AS `EE No`, "
                + "rws_engineer_name AS `RWS Engineer Name`, rws_engineer_designation AS `RWS Engineer Designation`, "
                + "rws_aee_name AS `RWS AEE Name`, rws_ee_name AS `RWS EE Name` "
                + "FROM pdo_village_data_new "
                + "ORDER BY pdo_taluka, pdo_gram_panchayat";

        JSONObject json = new JSONObject();
        json.put("success", true);
        json.put("result", runQuery(conn, sql));
        return json;
    }

    private JSONObject handleHistory(Connection conn, String gpCode) throws Exception {
        String sql
                = "SELECT DATE_FORMAT(action_at, '%Y-%m-%d %H:%i:%s') AS `Changed At`, "
                + "action_by AS `Changed By`, "
                + "pdo_pdo_officer AS `PDO Officer`, pdo_pdo_no1 AS `PDO No`, "
                + "pdo_eo_officer AS `EO Officer`, pdo_eo_no1 AS `EO No`, "
                + "CASE WHEN NULLIF(TRIM(rws_engineer_name), '') IS NULL THEN '' ELSE CONCAT(rws_engineer_name, ' (', CASE WHEN UPPER(rws_engineer_designation) LIKE '%JUNIOR%' OR UPPER(rws_engineer_designation) = 'JE' THEN 'JE' ELSE 'AE' END, ')') END AS `AE/JE Officer`, "
                + "rws_engineer_phone AS `AE/JE No`, rws_aee_name AS `AEE Officer`, "
                + "rws_aee_phone AS `AEE No`, rws_ee_name AS `EE Officer`, rws_ee_phone AS `EE No` "
                + "FROM pdo_village_data_history WHERE pdo_gram_panchayat_code = ? "
                + "ORDER BY action_at DESC, id DESC";

        JSONObject json = new JSONObject();
        json.put("success", true);
        json.put("result", runQuery(conn, sql, gpCode));
        return json;
    }

    private JSONObject handleUpdate(Connection conn, JSONObject req) throws Exception {
        String gpCode = req.optString("gpCode", "");
        String pdoName = req.optString("pdoOfficer", "");
        String pdoNo = req.optString("pdoNo", "");
        String eoName = req.optString("eoOfficer", "");
        String eoNo = req.optString("eoNo", "");
        String rwsEngineerName = req.optString("rwsEngineerName", "");
        String rwsEngineerDesignation = req.optString("rwsEngineerDesignation", "");
        String rwsEngineerNo = req.optString("rwsEngineerNo", "");
        String rwsAeeName = req.optString("rwsAeeName", "");
        String rwsAeeNo = req.optString("rwsAeeNo", "");
        String rwsEeName = req.optString("rwsEeName", "");
        String rwsEeNo = req.optString("rwsEeNo", "");
        String modifiedBy = req.optString("username", "test");

        if (gpCode.isEmpty()) {
            JSONObject json = new JSONObject();
            json.put("success", false);
            json.put("result", "gpCode is required");
            return json;
        }
        if (!rwsEngineerName.trim().isEmpty()
                && !("AE".equalsIgnoreCase(rwsEngineerDesignation) || "JE".equalsIgnoreCase(rwsEngineerDesignation))) {
            JSONObject json = new JSONObject();
            json.put("success", false);
            json.put("result", "AE/JE designation must be AE or JE");
            return json;
        }
        if (!validOptionalMobile(rwsEngineerNo) || !validOptionalMobile(rwsAeeNo) || !validOptionalMobile(rwsEeNo)) {
            JSONObject json = new JSONObject();
            json.put("success", false);
            json.put("result", "RWS officer numbers must contain 10 digits");
            return json;
        }

        boolean previousAutoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
        String oldPdoNo = "";
        String oldEoNo = "";
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT pdo_pdo_no1, pdo_eo_no1 FROM pdo_village_data_new WHERE pdo_gram_panchayat_code = ?")) {
            stmt.setString(1, gpCode);
            try (ResultSet rows = stmt.executeQuery()) {
                if (rows.next()) {
                    oldPdoNo = rows.getString("pdo_pdo_no1");
                    oldEoNo = rows.getString("pdo_eo_no1");
                }
            }
        }
        // 1) snapshot current row into history, BEFORE overwriting it
        String historySql
                = "INSERT INTO pdo_village_data_history ("
                + "pdo_gram_panchayat_code, pdo_taluka, pdo_gram_panchayat, "
                + "pdo_pdo_officer, pdo_pdo_no1, "
                + "pdo_eo_officer, pdo_eo_no1, "
                + "rws_engineer_name, rws_engineer_designation, rws_engineer_phone, "
                + "rws_aee_name, rws_aee_phone, rws_ee_name, rws_ee_phone, action_by, action_at) "
                + "SELECT pdo_gram_panchayat_code, pdo_taluka, pdo_gram_panchayat, "
                + "pdo_pdo_officer, pdo_pdo_no1, "
                + "pdo_eo_officer, pdo_eo_no1, "
                + "rws_engineer_name, rws_engineer_designation, rws_engineer_phone, "
                + "rws_aee_name, rws_aee_phone, rws_ee_name, rws_ee_phone, ?, NOW() "
                + "FROM pdo_village_data_new WHERE pdo_gram_panchayat_code = ?";

        PreparedStatement histStmt = conn.prepareStatement(historySql);
        histStmt.setString(1, modifiedBy);
        histStmt.setString(2, gpCode);
        int histRows = histStmt.executeUpdate();
        histStmt.close();

        if (histRows == 0) {
            conn.rollback();
            JSONObject json = new JSONObject();
            json.put("success", false);
            json.put("result", "Gram Panchayat code not found");
            return json;
        }

        // 2) apply the update — taluka / gram panchayat are never touched
        String updateSql
                = "UPDATE pdo_village_data_new SET "
                + "pdo_pdo_officer = ?, pdo_pdo_no1 = ?, "
                + "pdo_eo_officer = ?, pdo_eo_no1 = ?, "
                + "rws_engineer_name = ?, rws_engineer_designation = ?, rws_engineer_phone = ?, "
                + "rws_aee_name = ?, rws_aee_phone = ?, rws_ee_name = ?, rws_ee_phone = ? "
                + "WHERE pdo_gram_panchayat_code = ?";

        PreparedStatement updStmt = conn.prepareStatement(updateSql);
        updStmt.setString(1, pdoName);
        updStmt.setString(2, pdoNo);
        updStmt.setString(3, eoName);
        updStmt.setString(4, eoNo);
        updStmt.setString(5, rwsEngineerName.trim());
        updStmt.setString(6, rwsEngineerDesignation.trim().toUpperCase());
        updStmt.setString(7, rwsEngineerNo.trim());
        updStmt.setString(8, rwsAeeName.trim());
        updStmt.setString(9, rwsAeeNo.trim());
        updStmt.setString(10, rwsEeName.trim());
        updStmt.setString(11, rwsEeNo.trim());
        updStmt.setString(12, gpCode);
        updStmt.executeUpdate();
        updStmt.close();

        // Keep the central login accounts synchronized with village assignments.
        syncOfficerAccount(conn, oldPdoNo, pdoName, pdoNo, 36, "PDO");
        syncOfficerAccount(conn, oldEoNo, eoName, eoNo, 37, "EO");
        conn.commit();

        JSONObject json = new JSONObject();
        json.put("success", true);
        json.put("result", "Updated successfully");
        return json;
        } catch (Exception error) {
            conn.rollback();
            throw error;
        } finally {
            conn.setAutoCommit(previousAutoCommit);
        }
    }

    private boolean validOptionalMobile(String mobile) {
        return mobile == null || mobile.trim().isEmpty() || mobile.trim().matches("[0-9]{10}");
    }

    private void syncOfficerAccount(Connection conn, String oldMobile, String name, String mobile,
            int roleCode, String roleName) throws Exception {
        if (mobile == null || !mobile.matches("[0-9]{10}") || name == null || name.trim().isEmpty()) {
            return;
        }

        String findSql = "SELECT id FROM officer_account_master "
                + "WHERE role_code = ? AND mobile_number = ?";
        long accountId = 0;
        try (PreparedStatement stmt = conn.prepareStatement(findSql)) {
            stmt.setInt(1, roleCode);
            stmt.setString(2, oldMobile == null ? "" : oldMobile);
            try (ResultSet rows = stmt.executeQuery()) {
                if (rows.next()) {
                    accountId = rows.getLong("id");
                }
            }
        }

        if (accountId == 0) {
            try (PreparedStatement stmt = conn.prepareStatement(findSql)) {
                stmt.setInt(1, roleCode);
                stmt.setString(2, mobile);
                try (ResultSet rows = stmt.executeQuery()) {
                    if (rows.next()) accountId = rows.getLong("id");
                }
            }
        }

        if (accountId > 0) {
            try (PreparedStatement stmt = conn.prepareStatement(
                    "UPDATE officer_account_master SET mobile_number=?, officer_name=?, updated_at=NOW() WHERE id=?")) {
                stmt.setString(1, mobile);
                stmt.setString(2, name.trim());
                stmt.setLong(3, accountId);
                stmt.executeUpdate();
            }
            return;
        }

        String insertSql = "INSERT INTO officer_account_master "
                + "(mobile_number, officer_name, role_code, role_name, password_ciphertext, status) "
                + "VALUES (?,?,?,?,?,'A')";
        try (PreparedStatement stmt = conn.prepareStatement(insertSql)) {
            stmt.setString(1, mobile);
            stmt.setString(2, name.trim());
            stmt.setInt(3, roleCode);
            stmt.setString(4, roleName);
            stmt.setString(5, OfficerCrypto.encrypt("Test@123"));
            stmt.executeUpdate();
        }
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
                json = handleHistory(conn, req.optString("gpCode", ""));
            } else if ("update".equals(action)) {
                json = handleUpdate(conn, req);
            } else {
                json.put("success", false);
                json.put("result", "Unknown action: " + action);
            }

        } catch (Exception e) {
            json.put("success", false);
            json.put("result", e.getMessage());
            Config.log("ERROR ON /village-master: " + Config.getStackTrace(e));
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
