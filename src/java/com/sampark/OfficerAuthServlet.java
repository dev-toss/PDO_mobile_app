package com.sampark;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.Charset;
import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Base64;
import java.util.ResourceBundle;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.PBEParameterSpec;
import javax.servlet.ServletException;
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
    private static final byte[] SALT = new byte[] {-34, 51, 16, 18, -34, 51, 16, 18};

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        String role = sessionRole(request);
        JSONObject result = new JSONObject();
        result.put("authenticated", role != null);
        if (role != null) {
            result.put("role", role);
            result.put("dashboard", dashboardPath(role));
        }
        response.getWriter().write(result.toString());
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        JSONObject result = new JSONObject();
        try {
            JSONObject body = new JSONObject(readBody(request));
            if ("logout".equals(body.optString("action", ""))) {
                HttpSession current = request.getSession(false);
                if (current != null) current.invalidate();
                clearSessionCookie(request, response);
                result.put("success", true);
                response.getWriter().write(result.toString());
                return;
            }
            HttpSession previousSession = request.getSession(false);
            if (previousSession != null
                    && previousSession.getAttribute(SESSION_ROLE) != null) {
                previousSession.invalidate();
            }
            String loginId = body.optString("username", "").trim();
            String password = body.optString("password", "");
            String requestedRole = body.optString("role", "").trim().toUpperCase();
            String expectedRoleCode = roleCode(requestedRole);
            if (expectedRoleCode == null) {
                response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                result.put("success", false);
                result.put("message", "This dashboard role is not configured on the server.");
            } else if (loginId.isEmpty() || password.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                result.put("success", false);
                result.put("message", "Enter your user ID, password, and dashboard role.");
            } else {
                authenticate(request, loginId, password, requestedRole, expectedRoleCode, result, response);
            }
        } catch (IllegalStateException error) {
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            result.put("success", false);
            result.put("message", error.getMessage());
        } catch (Exception error) {
            Config.log("Officer login failed: " + error.getClass().getSimpleName());
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            result.put("success", false);
            result.put("message", "Unable to sign in right now. Please try again.");
        }
        response.getWriter().write(result.toString());
    }

    private void authenticate(HttpServletRequest request, String loginId, String password,
            String role, String roleCode, JSONObject result, HttpServletResponse response)
            throws Exception {
        String submittedCipher = encrypt(password);
        try (Connection connection = Config.getConnection()) {
            if (connection == null) {
                throw new IllegalStateException("Officer authentication database is unavailable.");
            }
            String sql = "SELECT u_password, u_role, u_status, u_mobile "
                    + "FROM asterisk.tbl_users WHERE u_login_id = ? AND u_role = ?";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, loginId);
                statement.setString(2, roleCode);
                try (ResultSet rows = statement.executeQuery()) {
                    if (!rows.next()
                            || !"A".equalsIgnoreCase(rows.getString("u_status"))
                            || !constantTimeEquals(submittedCipher, rows.getString("u_password"))) {
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                        result.put("success", false);
                        result.put("message", "User ID, password, or selected dashboard is incorrect.");
                        return;
                    }
                    String mobile = rows.getString("u_mobile");
                    String dashboardIdentity = mobile == null || mobile.trim().isEmpty()
                            ? loginId : mobile.trim();
                    HttpSession session = request.getSession(true);
                    request.changeSessionId();
                    session.setMaxInactiveInterval(0);
                    session.setAttribute(SESSION_ROLE, role);
                    session.setAttribute(SESSION_LOGIN, loginId);
                    session.setAttribute(SESSION_IDENTITY, dashboardIdentity);
                    persistSessionCookie(request, response, session.getId());
                    result.put("success", true);
                    result.put("role", role);
                    result.put("dashboard", dashboardPath(role));
                }
            }
        }
    }

    private static void persistSessionCookie(
            HttpServletRequest request, HttpServletResponse response, String sessionId) {
        response.setHeader("Set-Cookie", "JSESSIONID=" + sessionId
                + "; Path=" + request.getContextPath() + "/; Max-Age=315360000"
                + "; HttpOnly; Secure; SameSite=Lax");
    }

    private static void clearSessionCookie(
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Set-Cookie", "JSESSIONID=; Path=" + request.getContextPath()
                + "/; Max-Age=0; HttpOnly; Secure; SameSite=Lax");
    }

    private static String readBody(HttpServletRequest request) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
        }
        return body.toString();
    }

    static String roleCode(String role) {
        if (role == null) return null;
        switch (role.toUpperCase()) {
            case "NODAL": return "35";
            case "PDO": return "36";
            case "EO": return "37";
            case "CEO": return "38";
            default: return null;
        }
    }

    static String dashboardPath(String role) {
        switch (role) {
            case "NODAL": return "index.html";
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
        String sessionIdentity = dashboardIdentity(request);
        return sessionIdentity.isEmpty() ? requestValue : sessionIdentity;
    }

    static boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) return false;
        return java.security.MessageDigest.isEqual(
                left.getBytes(Charset.forName("UTF-8")),
                right.getBytes(Charset.forName("UTF-8")));
    }

    private static String encrypt(String plainText) throws GeneralSecurityException {
        String password;
        try {
            password = ResourceBundle.getBundle("db").getString("officer.auth.password").trim();
        } catch (Exception error) {
            throw new IllegalStateException(
                    "Officer authentication is not configured in the deployed db.properties.");
        }
        if (password.isEmpty()) {
            throw new IllegalStateException(
                    "Officer authentication is not configured in the deployed db.properties.");
        }
        SecretKeyFactory keyFactory = SecretKeyFactory.getInstance("PBEWithMD5AndDES");
        javax.crypto.SecretKey key = keyFactory.generateSecret(
                new PBEKeySpec(password.toCharArray()));
        Cipher cipher = Cipher.getInstance("PBEWithMD5AndDES");
        cipher.init(Cipher.ENCRYPT_MODE, key,
                new PBEParameterSpec(SALT, 20));
        // Match the existing CRM encrypt() implementation's platform-default encoding.
        return Base64.getEncoder().encodeToString(cipher.doFinal(plainText.getBytes()));
    }
}
