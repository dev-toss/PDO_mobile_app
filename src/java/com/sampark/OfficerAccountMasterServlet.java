package com.sampark;

import java.io.BufferedReader;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.json.JSONArray;
import org.json.JSONObject;

public class OfficerAccountMasterServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        try {
            authorize(request);
            JSONArray accounts = new JSONArray();
            String role = request.getParameter("role");
            String status = request.getParameter("status");
            String reset = request.getParameter("reset");
            String search = request.getParameter("search");
            int requestedPage = positiveInt(request.getParameter("page"), 1);
            int pageSize = pageSize(request.getParameter("pageSize"));
            StringBuilder filters = new StringBuilder(" FROM officer_account_master WHERE 1=1");
            List<String> parameters = new ArrayList<String>();
            if (role != null && !role.trim().isEmpty()) {
                filters.append(" AND role_name = ?");
                parameters.add(role.trim().toUpperCase());
            }
            if (status != null && !status.trim().isEmpty()) {
                filters.append(" AND status = ?");
                parameters.add(status.trim().toUpperCase());
            }
            if ("pending".equalsIgnoreCase(reset)) filters.append(" AND reset_requested = 1");
            if (search != null && !search.trim().isEmpty()) {
                filters.append(" AND (mobile_number LIKE ? OR officer_name LIKE ?)");
                parameters.add("%" + search.trim() + "%");
                parameters.add("%" + search.trim() + "%");
            }
            try (Connection connection = Config.getConnection();
                 PreparedStatement countStatement = connection.prepareStatement("SELECT COUNT(*)" + filters)) {
                bindParameters(countStatement, parameters);
                int totalCount;
                try (ResultSet countRows = countStatement.executeQuery()) {
                    countRows.next();
                    totalCount = countRows.getInt(1);
                }

                int totalPages = totalCount == 0 ? 1 : (totalCount + pageSize - 1) / pageSize;
                int currentPage = Math.min(requestedPage, totalPages);
                int offset = (currentPage - 1) * pageSize;
                String query = "SELECT id, mobile_number, officer_name, role_code, role_name, status, "
                        + "reset_requested, password_ciphertext, created_at, updated_at, last_login_at"
                        + filters + " ORDER BY role_code, officer_name LIMIT ? OFFSET ?";
                try (PreparedStatement statement = connection.prepareStatement(query)) {
                    bindParameters(statement, parameters);
                    statement.setInt(parameters.size() + 1, pageSize);
                    statement.setInt(parameters.size() + 2, offset);
                    try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        JSONObject account = new JSONObject();
                        account.put("id", rows.getLong("id"));
                        account.put("mobileNumber", rows.getString("mobile_number"));
                        account.put("officerName", rows.getString("officer_name"));
                        account.put("roleCode", rows.getInt("role_code"));
                        account.put("roleName", rows.getString("role_name"));
                        account.put("status", rows.getString("status"));
                        account.put("resetRequested", rows.getBoolean("reset_requested"));
                        account.put("currentPassword", OfficerCrypto.decrypt(rows.getString("password_ciphertext")));
                        account.put("createdAt", rows.getString("created_at"));
                        account.put("updatedAt", rows.getString("updated_at"));
                        account.put("lastLoginAt", rows.getString("last_login_at"));
                        accounts.put(account);
                    }
                    }
                }
                JSONObject responseBody = new JSONObject()
                        .put("success", true)
                        .put("accounts", accounts)
                        .put("totalCount", totalCount)
                        .put("page", currentPage)
                        .put("pageSize", pageSize);
                response.getWriter().write(responseBody.toString());
            }
        } catch (Exception error) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.getWriter().write(new JSONObject().put("success", false).put("message", error.getMessage()).toString());
        }
    }

    private static void bindParameters(PreparedStatement statement, List<String> parameters) throws Exception {
        for (int index = 0; index < parameters.size(); index++) {
            statement.setString(index + 1, parameters.get(index));
        }
    }

    private static int positiveInt(String value, int fallback) {
        try {
            int parsed = Integer.parseInt(value == null ? "" : value);
            return parsed > 0 ? parsed : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static int pageSize(String value) {
        int parsed = positiveInt(value, 10);
        return parsed == 25 || parsed == 50 || parsed == 100 ? parsed : 10;
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        request.setCharacterEncoding("UTF-8");
        try {
            authorize(request);
            JSONObject body = new JSONObject(readBody(request));
            String action = body.optString("action", "");
            if ("create".equals(action)) save(body, true);
            else if ("save".equals(action)) save(body, false);
            else if ("update".equals(action)) update(body);
            else if ("reset".equals(action)) reset(body);
            else if ("toggle".equals(action)) toggle(body);
            else throw new IllegalArgumentException("Unknown account action");
            response.getWriter().write(new JSONObject().put("success", true).toString());
        } catch (Exception error) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write(new JSONObject().put("success", false).put("message", error.getMessage()).toString());
        }
    }

    private void save(JSONObject body, boolean createOnly) throws Exception {
        String mobile = body.optString("mobileNumber", "").trim();
        String name = body.optString("officerName", "").trim();
        String role = body.optString("roleName", "").trim().toUpperCase();
        String password = body.optString("password", "");
        if (createOnly && (password.isEmpty() || password.length() > 200)) {
            throw new IllegalArgumentException("Enter a password of up to 200 characters");
        }
        if (password.isEmpty()) password = "Test@123";
        int roleCode = roleCode(role);
        if (!mobile.matches("[0-9]{10}") || name.isEmpty() || name.length() > 200 || roleCode == 0) {
            throw new IllegalArgumentException("Mobile, name, and role are required");
        }
        String insert = "INSERT INTO officer_account_master "
                + "(mobile_number, officer_name, role_code, role_name, password_ciphertext, status) ";
        String values = createOnly
                ? "SELECT ?,?,?,?,?,'A' FROM (SELECT 1 AS seed) s "
                    + "LEFT JOIN officer_account_master existing ON existing.mobile_number=? WHERE existing.id IS NULL"
                : "VALUES (?,?,?,?,?,'A') ON DUPLICATE KEY UPDATE officer_name=VALUES(officer_name), "
                    + "password_ciphertext=VALUES(password_ciphertext), status='A', updated_at=NOW()";
        try (Connection connection = Config.getConnection();
             PreparedStatement statement = connection.prepareStatement(insert + values)) {
            statement.setString(1, mobile);
            statement.setString(2, name);
            statement.setInt(3, roleCode);
            statement.setString(4, role);
            statement.setString(5, OfficerCrypto.encrypt(password));
            if (createOnly) statement.setString(6, mobile);
            if (statement.executeUpdate() == 0 && createOnly) {
                throw new IllegalArgumentException("This mobile number already has an officer account.");
            }
        }
    }

    private void reset(JSONObject body) throws Exception {
        String mobile = body.optString("mobileNumber", "").trim();
        String role = body.optString("roleName", "").trim().toUpperCase();
        String password = body.optString("password", "");
        int roleCode = roleCode(role);
        if (!mobile.matches("[0-9]{10}") || roleCode == 0 || password.isEmpty()) {
            throw new IllegalArgumentException("Mobile, role, and password are required");
        }
        try (Connection connection = Config.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE officer_account_master SET password_ciphertext=?, reset_requested=0, updated_at=NOW() "
                     + "WHERE mobile_number=? AND role_code=?")) {
            statement.setString(1, OfficerCrypto.encrypt(password));
            statement.setString(2, mobile);
            statement.setInt(3, roleCode);
            if (statement.executeUpdate() != 1) throw new IllegalArgumentException("Officer account not found");
        }
    }

    private void update(JSONObject body) throws Exception {
        long id = body.optLong("id", 0);
        String mobile = body.optString("mobileNumber", "").trim();
        String name = body.optString("officerName", "").trim();
        String role = body.optString("roleName", "").trim().toUpperCase();
        String password = body.optString("password", "");
        String status = "D".equalsIgnoreCase(body.optString("status", "")) ? "D" : "A";
        int roleCode = roleCode(role);
        validateOfficer(id, mobile, name, roleCode, password);
        try (Connection connection = Config.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE officer_account_master SET mobile_number=?, officer_name=?, role_code=?, role_name=?, "
                     + "password_ciphertext=?, status=?, reset_requested=0, updated_at=NOW() WHERE id=?")) {
            statement.setString(1, mobile);
            statement.setString(2, name);
            statement.setInt(3, roleCode);
            statement.setString(4, role);
            statement.setString(5, OfficerCrypto.encrypt(password));
            statement.setString(6, status);
            statement.setLong(7, id);
            if (statement.executeUpdate() != 1) throw new IllegalArgumentException("Officer account not found");
        }
    }

    private void validateOfficer(long id, String mobile, String name, int roleCode,
            String password) {
        if (id <= 0) throw new IllegalArgumentException("Invalid officer account");
        if (!mobile.matches("[0-9]{10}")) {
            throw new IllegalArgumentException("Mobile number must contain exactly 10 digits");
        }
        if (name.isEmpty() || name.length() > 200) {
            throw new IllegalArgumentException("Officer name is required and must be at most 200 characters");
        }
        if (roleCode == 0) throw new IllegalArgumentException("Invalid officer role");
        if (password.isEmpty() || password.length() > 200) {
            throw new IllegalArgumentException("Password is required and must be at most 200 characters");
        }
    }

    private void toggle(JSONObject body) throws Exception {
        String mobile = body.optString("mobileNumber", "").trim();
        int roleCode = roleCode(body.optString("roleName", "").trim().toUpperCase());
        String status = "A".equalsIgnoreCase(body.optString("status", "")) ? "D" : "A";
        try (Connection connection = Config.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE officer_account_master SET status=?, updated_at=NOW() WHERE mobile_number=? AND role_code=?")) {
            statement.setString(1, status);
            statement.setString(2, mobile);
            statement.setInt(3, roleCode);
            statement.executeUpdate();
        }
    }

    private void authorize(HttpServletRequest request) {
        // Access is restricted by the protected admin deployment/network in this showcase.
    }

    private int roleCode(String role) {
        return OfficerRoles.code(role);
    }

    private String readBody(HttpServletRequest request) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
        }
        return body.toString();
    }
}
