package com.sampark;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import org.json.JSONObject;

public class OfficerAuthServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;
    static final String SESSION_ROLE = "officerRole";
    static final String SESSION_LOGIN = "officerLoginId";
    static final String SESSION_IDENTITY = "officerDashboardIdentity";

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        JSONObject result = new JSONObject();
        String role = sessionRole(request);
        result.put("authenticated", role != null);
        if (role != null) result.put("role", role).put("dashboard", dashboardPath(role));
        response.getWriter().write(result.toString());
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        JSONObject result = new JSONObject();
        try {
            JSONObject body = new JSONObject(readBody(request));
            String action = body.optString("action", "");
            if ("logout".equals(action)) {
                HttpSession session = request.getSession(false);
                if (session != null) session.invalidate();
                clearSessionCookie(request, response);
                result.put("success", true);
            } else if ("forgot".equals(action)) {
                requestReset(body.optString("username", "").trim(), result, response);
            } else {
                HttpSession previous = request.getSession(false);
                if (previous != null && previous.getAttribute(SESSION_ROLE) != null) previous.invalidate();
                String loginId = body.optString("username", "").trim();
                String password = body.optString("password", "");
                String role = body.optString("role", "").trim().toUpperCase();
                String roleCode = roleCode(role);
                if (roleCode == null || loginId.isEmpty() || password.isEmpty()) {
                    response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    result.put("success", false).put("message", "Enter mobile number, password, and role.");
                } else authenticate(request, loginId, password, role, roleCode, result, response);
            }
        } catch (IllegalStateException error) {
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            result.put("success", false).put("message", error.getMessage());
        } catch (Exception error) {
            Config.log("Officer login failed: " + error.getClass().getSimpleName());
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            result.put("success", false).put("message", "Unable to process the request.");
        }
        response.getWriter().write(result.toString());
    }

    private void authenticate(HttpServletRequest request, String mobile, String password,
            String role, String roleCode, JSONObject result, HttpServletResponse response) throws Exception {
        if (!mobile.matches("[0-9]{10}")) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            result.put("success", false).put("message", "Enter a valid 10-digit mobile number.");
            return;
        }
        try (Connection connection = Config.getConnection()) {
            if (connection == null) throw new IllegalStateException("Officer authentication database is unavailable.");
            String sql = "SELECT password_ciphertext, status FROM officer_account_master "
                    + "WHERE mobile_number = ? AND role_code = ?";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, mobile);
                statement.setInt(2, Integer.parseInt(roleCode));
                try (ResultSet rows = statement.executeQuery()) {
                    if (!rows.next() || !"A".equalsIgnoreCase(rows.getString("status"))
                            || !constantTimeEquals(password, OfficerCrypto.decrypt(rows.getString("password_ciphertext")))) {
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                        result.put("success", false).put("message", "Mobile number, password, or role is incorrect.");
                        return;
                    }
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE officer_account_master SET last_login_at = NOW(), updated_at = NOW() WHERE mobile_number = ? AND role_code = ?")) {
                        update.setString(1, mobile);
                        update.setInt(2, Integer.parseInt(roleCode));
                        update.executeUpdate();
                    }
                    HttpSession session = request.getSession(true);
                    request.changeSessionId();
                    session.setMaxInactiveInterval(0);
                    session.setAttribute(SESSION_ROLE, role);
                    session.setAttribute(SESSION_LOGIN, mobile);
                    session.setAttribute(SESSION_IDENTITY, mobile);
                    persistSessionCookie(request, response, session.getId());
                    result.put("success", true).put("role", role).put("dashboard", dashboardPath(role));
                }
            }
        }
    }

    private void requestReset(String mobile, JSONObject result, HttpServletResponse response) throws Exception {
        if (!mobile.matches("[0-9]{10}")) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            result.put("success", false).put("message", "Enter a valid 10-digit mobile number.");
            return;
        }
        try (Connection connection = Config.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE officer_account_master SET reset_requested = 1, updated_at = NOW() WHERE mobile_number = ?")) {
            statement.setString(1, mobile);
            statement.executeUpdate();
        }
        result.put("success", true).put("message", "Password reset request sent to User Master.");
    }

    private static String roleCode(String role) {
        switch (role == null ? "" : role.toUpperCase()) {
            case "PDO": return "36";
            case "EO": return "37";
            case "CEO": return "38";
            default: return null;
        }
    }

    static String dashboardPath(String role) {
        switch (role) {
            case "PDO": return "pdodashboard.html";
            case "EO": return "eodashboard.html";
            case "CEO": return "ceodashboard.html";
            default: throw new IllegalArgumentException("Unknown officer role");
        }
    }

    static String sessionRole(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object value = session == null ? null : session.getAttribute(SESSION_ROLE);
        return value == null ? null : value.toString();
    }

    static String dashboardIdentity(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object value = session == null ? null : session.getAttribute(SESSION_IDENTITY);
        return value == null ? "" : value.toString();
    }

    static String identityOrRequestValue(HttpServletRequest request, String requestValue) {
        String identity = dashboardIdentity(request);
        return identity.isEmpty() ? requestValue : identity;
    }

    static boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) return false;
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    private static String readBody(HttpServletRequest request) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
        }
        return body.toString();
    }

    private static void persistSessionCookie(HttpServletRequest request, HttpServletResponse response, String id) {
        response.setHeader("Set-Cookie", "JSESSIONID=" + id + "; Path=" + request.getContextPath()
                + "/; Max-Age=315360000; HttpOnly; Secure; SameSite=Lax");
    }

    private static void clearSessionCookie(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Set-Cookie", "JSESSIONID=; Path=" + request.getContextPath()
                + "/; Max-Age=0; HttpOnly; Secure; SameSite=Lax");
    }
}
