package com.sampark;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Arrays;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

import org.json.JSONArray;
import org.json.JSONObject;

@MultipartConfig(
        maxFileSize = CitizenComplaintServlet.MAX_ATTACHMENT_BYTES,
        maxRequestSize = CitizenComplaintServlet.MAX_ATTACHMENT_BYTES + 1024 * 1024 // multipart overhead
)
public class CitizenComplaintServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int PASSWORD_ITERATIONS = 210000;
    private static final int PASSWORD_SALT_BYTES = 16;
    private static final int PASSWORD_HASH_BYTES = 32;
    private static final String SESSION_ACCOUNT_ID = "citizenAccountId";
    private static final String SESSION_CSRF_TOKEN = "citizenCsrfToken";
    private static final byte[] DUMMY_PASSWORD_SALT = new byte[PASSWORD_SALT_BYTES];
    private static final long MAX_PHOTO_BYTES = 200L * 1024L;
    static final long MAX_ATTACHMENT_BYTES = 5L * 1024 * 1024;
    private static final String SIZE_ERROR = "Photos and voice note must total no more than 5 MB.";

    private static final Map<String, String> ALLOWED_MEDIA_TYPES = new HashMap<String, String>();

    static {
        ALLOWED_MEDIA_TYPES.put("image/jpeg", ".jpg");
        ALLOWED_MEDIA_TYPES.put("image/png", ".png");
        ALLOWED_MEDIA_TYPES.put("image/webp", ".webp");
        ALLOWED_MEDIA_TYPES.put("audio/webm", ".webm");
        ALLOWED_MEDIA_TYPES.put("audio/wav", ".wav");
        ALLOWED_MEDIA_TYPES.put("audio/x-wav", ".wav");
        ALLOWED_MEDIA_TYPES.put("audio/mpeg", ".mp3");
        ALLOWED_MEDIA_TYPES.put("audio/mp4", ".m4a");
        ALLOWED_MEDIA_TYPES.put("audio/ogg", ".ogg");
        ALLOWED_MEDIA_TYPES.put("audio/3gpp", ".3gp");
    }

    private static final class CitizenAccount {
        private final long id;
        private final String phone;
        private final String name;
        private final byte[] salt;
        private final byte[] passwordHash;
        private final int passwordIterations;

        private CitizenAccount(long id, String phone, String name, byte[] salt,
                byte[] passwordHash, int passwordIterations) {
            this.id = id;
            this.phone = phone;
            this.name = name;
            this.salt = salt;
            this.passwordHash = passwordHash;
            this.passwordIterations = passwordIterations;
        }
    }

    private JSONObject response(boolean success, Object result) {
        JSONObject json = new JSONObject();
        json.put("success", success);
        json.put("result", result);
        return json;
    }

    private void writeJson(HttpServletResponse response, JSONObject json) throws IOException {
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.getWriter().print(json.toString());
    }

    private JSONObject runLookup(String action, String taluka) throws Exception {
        String sql;
        if ("talukas".equals(action)) {
            sql = "SELECT DISTINCT pdo_taluka AS label "
                    + "FROM pdo_village_data_new "
                    + "WHERE pdo_enabled = '1' AND pdo_taluka <> '' "
                    + "ORDER BY pdo_taluka";
        } else if ("villages".equals(action)) {
            if (taluka.isEmpty()) {
                return response(false, "Taluka is required");
            }
            sql = "SELECT DISTINCT pdo_gram_panchayat AS label "
                    + "FROM pdo_village_data_new "
                    + "WHERE pdo_enabled = '1' AND pdo_taluka = ? "
                    + "AND pdo_gram_panchayat <> '' ORDER BY pdo_gram_panchayat";
        } else if ("categories".equals(action)) {
            sql = "SELECT DISTINCT gn_text AS label FROM general_setting "
                    + "WHERE gn_type = 'CATEGORY' ORDER BY gn_text";
        } else {
            return response(false, "Unknown lookup");
        }

        try (Connection conn = Config.getConnection()) {
            if (conn == null) {
                throw new IllegalStateException("Database connection unavailable");
            }
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                if ("villages".equals(action)) {
                    stmt.setString(1, taluka);
                }
                try (ResultSet rs = stmt.executeQuery()) {
                    JSONArray rows = new JSONArray();
                    while (rs.next()) {
                        rows.put(rs.getString("label"));
                    }
                    return response(true, rows);
                }
            }
        }
    }

    private JSONObject createComplaint(HttpServletRequest request) throws Exception {
        Collection<Part> parts;
        try {
            parts = request.getParts();
        } catch (IllegalStateException tooLarge) {
            throw new IllegalArgumentException(SIZE_ERROR, tooLarge);
        }
        if (!"submit".equals(value(request, "action"))) {
            return response(false, "Unknown complaint action");
        }
        HttpSession session = request.getSession(false);
        if (!hasValidCsrfToken(session, value(request, "csrfToken"))) {
            return response(false, "Your session expired. Sign in again and retry.");
        }
        CitizenAccount account = getAuthenticatedAccount(session);
        if (account == null) {
            return response(false, "Sign in before submitting a complaint");
        }
        String phone = account.phone;
        String name = account.name;
        String taluka = value(request, "taluka");
        String gramPanchayat = value(request, "gramPanchayat");
        String category = value(request, "category");
        // Multipart forms encode textarea newlines as CRLF; the browser counts each as one.
        String description = value(request, "description").replace("\r\n", "\n").replace('\r', '\n');

        if (!phone.matches("[0-9]{10}")) {
            return response(false, "Enter a valid 10-digit mobile number");
        }
        if (name.isEmpty() || name.length() > 200) {
            return response(false, "Enter your name (up to 200 characters)");
        }
        if (taluka.isEmpty() || gramPanchayat.isEmpty() || category.isEmpty()) {
            return response(false, "Select Taluka, Gram Panchayat and category");
        }
        if (description.isEmpty()) {
            return response(false, "Enter complaint details");
        }
        if (description.length() > 300) {
            return response(false, "Complaint description must not exceed 300 characters.");
        }

        List<Part> attachmentParts = getAttachments(parts);
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String accessCode = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        String tokenHash = sha256(accessCode);

        String ticketId;
        try (Connection conn = Config.getConnection()) {
            if (conn == null) {
                throw new IllegalStateException("Database connection unavailable");
            }
            // All new complaints use direct PDO/EO routing. The legacy browser
            // procedure required an intermediate Nodal assignment.
            MobileComplaintWorkflow.validateTalukReviewer(conn, category, taluka);
            String procedure = "sp_citizen_mobile_complaint_create_for_account";
            try (CallableStatement stmt = conn.prepareCall(
                    "{call " + procedure + "(?,?,?,?,?,?,?,?)}")) {
                stmt.setString(1, phone);
                stmt.setString(2, name);
                stmt.setString(3, taluka);
                stmt.setString(4, gramPanchayat);
                stmt.setString(5, category);
                stmt.setString(6, description);
                stmt.setString(7, tokenHash);
                stmt.setLong(8, account.id);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalStateException("Complaint procedure returned no ticket");
                    }
                    ticketId = rs.getString("ticket_id");
                }
            }
            MobileComplaintWorkflow.applyTalukReviewer(conn, ticketId, category, taluka);
            if (!isMobileCitizenRequest(request)) {
                try {
                    TicketAudit.record(conn, ticketId, "COMPLAINT_CREATED", phone,
                            null, "PDO_ACCEPTANCE_PENDING", null, null);
                } catch (SQLException auditError) {
                    Config.log("Ticket created without audit row: " + ticketId);
                }
            }
        }

        String attachmentWarning = saveAndAttachFiles(attachmentParts, ticketId);
        JSONObject result = new JSONObject();
        result.put("ticketId", ticketId);
        result.put("attachmentWarning", attachmentWarning);
        return response(true, result);
    }

    private boolean isMobileCitizenRequest(HttpServletRequest request) {
        if (request.getCookies() == null) return false;
        for (javax.servlet.http.Cookie cookie : request.getCookies()) {
            if ("pdo_mobile_app".equals(cookie.getName())
                    && "1".equals(cookie.getValue())) {
                return true;
            }
        }
        return false;
    }

    private List<Part> getAttachments(Collection<Part> parts) throws IOException {
        List<Part> attachments = new ArrayList<Part>();
        int photos = 0;
        int voiceNotes = 0;
        long totalSize = 0;
        for (Part part : parts) {
            if (!"attachments".equals(part.getName()) || part.getSize() == 0) {
                continue;
            }
            String normalizedType = resolveMediaType(part);
            if (normalizedType == null) {
                throw new IllegalArgumentException("Only image and audio attachments are supported");
            }
            if (normalizedType.startsWith("image/")) {
                if (++photos > 4) {
                    throw new IllegalArgumentException("Up to four photos per complaint.");
                }
                if (part.getSize() > MAX_PHOTO_BYTES) {
                    throw new IllegalArgumentException("Each photo must be 200 KB or smaller");
                }
            } else if (++voiceNotes > 1) {
                throw new IllegalArgumentException("Only one voice note is allowed per complaint.");
            }
            totalSize += part.getSize();
            if (totalSize > MAX_ATTACHMENT_BYTES) {
                throw new IllegalArgumentException(SIZE_ERROR);
            }
            attachments.add(part);
        }
        return attachments;
    }

    private String resolveMediaType(Part part) throws IOException {
        String declaredType = part.getContentType();
        String normalizedType = declaredType == null
                ? "" : declaredType.toLowerCase(Locale.ROOT).split(";", 2)[0].trim();
        if (ALLOWED_MEDIA_TYPES.containsKey(normalizedType)) {
            return normalizedType;
        }
        return detectMediaType(part);
    }

    static String detectMediaType(Part part) throws IOException {
        byte[] header = new byte[16];
        int length;
        try (InputStream input = new BufferedInputStream(part.getInputStream())) {
            length = input.read(header);
        }
        if (length >= 3 && (header[0] & 0xff) == 0xff
                && (header[1] & 0xff) == 0xd8 && (header[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (length >= 8 && header[0] == (byte) 0x89 && header[1] == 'P'
                && header[2] == 'N' && header[3] == 'G'
                && header[4] == 0x0d && header[5] == 0x0a
                && header[6] == 0x1a && header[7] == 0x0a) {
            return "image/png";
        }
        if (length >= 12 && header[0] == 'R' && header[1] == 'I'
                && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E'
                && header[10] == 'B' && header[11] == 'P') {
            return "image/webp";
        }
        if (length >= 12 && header[0] == 'R' && header[1] == 'I'
                && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'A'
                && header[10] == 'V' && header[11] == 'E') {
            return "audio/wav";
        }
        if (length >= 4 && header[0] == 'O' && header[1] == 'g'
                && header[2] == 'g' && header[3] == 'S') {
            return "audio/ogg";
        }
        if (length >= 4 && header[0] == 'I' && header[1] == 'D'
                && header[2] == '3') {
            return "audio/mpeg";
        }
        if (length >= 2 && (header[0] & 0xff) == 0xff
                && (header[1] & 0xe0) == 0xe0) {
            return "audio/mpeg";
        }
        if (length >= 8 && header[4] == 'f' && header[5] == 't'
                && header[6] == 'y' && header[7] == 'p') {
            String fileName = part.getSubmittedFileName();
            if (fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".m4a")) {
                return "audio/mp4";
            }
        }
        return null;
    }

    private String saveAndAttachFiles(List<Part> attachments, String ticketId) {
        if (attachments.isEmpty()) {
            return "";
        }

        List<String> storedPaths = new ArrayList<String>();
        File ticketDir = new File(Config.Upload_path, ticketId);
        try {
            if (!ticketDir.exists() && !ticketDir.mkdirs() && !ticketDir.exists()) {
                throw new IOException("Could not create ticket attachment directory");
            }

            for (Part part : attachments) {
                String contentType = resolveMediaType(part);
                if (contentType == null) {
                    throw new IllegalArgumentException("Unsupported attachment media type");
                }
                String fileName = UUID.randomUUID().toString().replace("-", "")
                        + ALLOWED_MEDIA_TYPES.get(contentType);
                try (InputStream input = part.getInputStream()) {
                    Files.copy(input, Paths.get(ticketDir.getAbsolutePath(), fileName));
                }
                storedPaths.add(ticketId + "/" + fileName);
            }

            String paths = String.join(",", storedPaths);
            try (Connection conn = Config.getConnection()) {
                if (conn == null) {
                    throw new IllegalStateException("Database connection unavailable");
                }
                conn.setAutoCommit(false);
                try (PreparedStatement stmt = conn.prepareStatement(
                        "UPDATE pdo_crm_data SET pdo_file_paths = ? WHERE pdo_ticket_id = ?")) {
                    stmt.setString(1, paths);
                    stmt.setString(2, ticketId);
                    if (stmt.executeUpdate() != 1) {
                        throw new IllegalStateException("Could not associate attachments with complaint");
                    }
                }
                for (String relativePath : storedPaths) {
                    TicketAudit.record(conn, ticketId, "MEDIA_UPLOADED", "Citizen",
                            null, null, relativePath.toLowerCase(Locale.ROOT).endsWith(".m4a")
                                    ? "VOICE_NOTE" : "PHOTO", relativePath);
                }
                conn.commit();
            }
            return "";
        } catch (Exception e) {
            for (String relativePath : storedPaths) {
                try {
                    Files.deleteIfExists(Paths.get(Config.Upload_path, relativePath));
                } catch (IOException cleanupError) {
                    Config.log("Could not remove incomplete citizen attachment: "
                            + Config.getStackTrace(cleanupError));
                }
            }
            Config.log("Citizen complaint attachment failure for ticket " + ticketId + ": "
                    + Config.getStackTrace(e));
            return "Complaint registered, but attachments could not be saved. Please contact support and provide your ticket number.";
        }
    }

    private String value(HttpServletRequest request, String name) {
        String value = request.getParameter(name);
        return value == null ? "" : value.trim();
    }

    private JSONObject sessionState(HttpServletRequest request) throws Exception {
        HttpSession session = request.getSession(true);
        JSONObject state = new JSONObject();
        state.put("csrfToken", getCsrfToken(session));
        CitizenAccount account = getAuthenticatedAccount(session);
        state.put("authenticated", account != null);
        if (account != null) {
            state.put("account", accountDetails(account));
        }
        return response(true, state);
    }

    private JSONObject accountDetails(CitizenAccount account) {
        JSONObject details = new JSONObject();
        details.put("phone", account.phone);
        details.put("name", account.name);
        return details;
    }

    private static boolean isResolved(String status) {
        switch (status.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "CLOSED_BY_PDO":
            case "APPROVED_AND_CLOSED":
            case "CEO_ACTION_TAKEN":
            case "CLOSED BY PDO":
            case "CEO CLOSED":
            case "APPROVED":
            case "CLOSED":
                return true;
            default:
                return false;
        }
    }

    private JSONObject accountHistory(HttpServletRequest request) throws Exception {
        CitizenAccount account = getAuthenticatedAccount(request.getSession(false));
        if (account == null) {
            return response(false, "Sign in to view your complaints");
        }

        String sql = "SELECT c.pdo_ticket_id, c.issue_category, c.pdo_taluka, "
                + "c.pdo_gram_panchayat, c.pdo_complaint_remarks, c.pdo_creation_date, "
                + "c.pdo_current_status, c.pdo_complaint_status, c.pdo_pdo_assigned, "
                + "c.pdo_pdo_remark, c.pdo_eo_remarks, c.pdo_eo_assigned AS reviewer_name, "
                + "CASE WHEN " + MobileComplaintWorkflow.CAN_REOPEN_SQL + " THEN 1 ELSE 0 END AS can_reopen, "
                + "(SELECT v.rws_engineer_designation FROM pdo_village_data_new v "
                + "WHERE v.pdo_taluka = c.pdo_taluka "
                + "AND v.pdo_gram_panchayat = c.pdo_gram_panchayat "
                + "AND v.pdo_enabled = '1' LIMIT 1) AS rws_engineer_designation "
                + "FROM pdo_crm_data c WHERE c.pdo_citizen_account_id = ? "
                + "AND c.pdo_submission_source = 'CITIZEN' "
                + "ORDER BY c.pdo_creation_date DESC";
        try (Connection conn = Config.getConnection()) {
            if (conn == null) {
                throw new IllegalStateException("Database connection unavailable");
            }
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setLong(1, account.id);
                try (ResultSet rs = stmt.executeQuery()) {
                    JSONArray complaints = new JSONArray();
                    int resolved = 0;
                    int notApplicable = 0;
                    while (rs.next()) {
                        JSONObject complaint = new JSONObject();
                        ResultSetMetaData metadata = rs.getMetaData();
                        for (int i = 1; i <= metadata.getColumnCount(); i++) {
                            String column = metadata.getColumnLabel(i);
                            if ("can_reopen".equalsIgnoreCase(column)) {
                                complaint.put("can_reopen", rs.getBoolean(i));
                            } else {
                                String value = rs.getString(i);
                                complaint.put(column, value == null ? "" : value);
                            }
                        }
                        String status = complaint.optString("pdo_current_status");
                        if (MobileComplaintWorkflow.NOT_APPLICABLE.equals(status)) {
                            notApplicable++;
                        } else if (isResolved(status)) {
                            resolved++;
                        }
                        complaints.put(complaint);
                    }
                    JSONObject counts = new JSONObject();
                    counts.put("total", complaints.length());
                    counts.put("resolved", resolved);
                    counts.put("notApplicable", notApplicable);
                    counts.put("pending", complaints.length() - resolved - notApplicable);
                    return response(true, complaints).put("counts", counts);
                }
            }
        }
    }

    private JSONObject accountAction(HttpServletRequest request, JSONObject body) throws Exception {
        String action = body.optString("action", "");
        HttpSession session = request.getSession(false);
        if (!hasValidCsrfToken(session, body.optString("csrfToken", ""))) {
            return response(false, "Your session expired. Refresh the page and retry.");
        }

        if ("signup".equals(action)) {
            return signUp(request, body);
        }
        if ("reopen".equals(action)) {
            CitizenAccount account = getAuthenticatedAccount(session);
            if (account == null) return response(false, "Sign in to reopen your complaint.");
            try (Connection conn = Config.getConnection()) {
                if (conn == null) throw new IllegalStateException("Database connection unavailable");
                conn.setAutoCommit(false);
                try {
                    boolean reopened = MobileComplaintWorkflow.reopen(conn,
                            body.optString("ticketId", "").trim(), account.id, account.phone);
                    conn.commit();
                    return reopened ? response(true, "Complaint reopened.")
                            : response(false, "This complaint cannot be reopened.");
                } catch (Exception error) {
                    conn.rollback();
                    throw error;
                }
            }
        }
        if ("login".equals(action)) {
            return logIn(request, body);
        }
        if ("logout".equals(action)) {
            session.invalidate();
            return sessionState(request);
        }
        return response(false, "Unknown account action");
    }

    private JSONObject signUp(HttpServletRequest request, JSONObject body) throws Exception {
        String phone = body.optString("phone", "").trim();
        String name = body.optString("name", "").trim();
        String password = body.optString("password", "");
        if (!phone.matches("[0-9]{10}")) {
            return response(false, "Enter a valid 10-digit mobile number");
        }
        if (name.isEmpty() || name.length() > 200) {
            return response(false, "Enter your name (up to 200 characters)");
        }
        if (password.length() < 8 || password.length() > 128) {
            return response(false, "Password must be between 8 and 128 characters");
        }

        byte[] salt = new byte[PASSWORD_SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        byte[] passwordHash = hashPassword(password, salt, PASSWORD_ITERATIONS);
        String sql = "INSERT INTO pdo_citizen_account "
                + "(phone_number, full_name, password_salt, password_hash, password_iterations) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = Config.getConnection()) {
            if (conn == null) {
                throw new IllegalStateException("Database connection unavailable");
            }
            try (PreparedStatement stmt = conn.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
                stmt.setString(1, phone);
                stmt.setString(2, name);
                stmt.setBytes(3, salt);
                stmt.setBytes(4, passwordHash);
                stmt.setInt(5, PASSWORD_ITERATIONS);
                stmt.executeUpdate();
                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Account insert returned no identifier");
                    }
                    CitizenAccount account = new CitizenAccount(keys.getLong(1), phone, name,
                            salt, passwordHash, PASSWORD_ITERATIONS);
                    return establishSession(request, account);
                }
            }
        } catch (SQLException e) {
            if ("23000".equals(e.getSQLState())) {
                return response(false, "An account already exists for this mobile number. Sign in instead.");
            }
            throw e;
        }
    }

    private JSONObject logIn(HttpServletRequest request, JSONObject body) throws Exception {
        String phone = body.optString("phone", "").trim();
        String password = body.optString("password", "");
        if (!phone.matches("[0-9]{10}") || password.isEmpty() || password.length() > 128) {
            return response(false, "Invalid mobile number or password");
        }

        CitizenAccount account = findAccountByPhone(phone);
        byte[] expectedHash = account == null
                ? hashPassword(password, DUMMY_PASSWORD_SALT, PASSWORD_ITERATIONS)
                : hashPassword(password, account.salt, account.passwordIterations);
        if (account == null || !MessageDigest.isEqual(account.passwordHash, expectedHash)) {
            return response(false, "Invalid mobile number or password");
        }
        return establishSession(request, account);
    }

    private JSONObject establishSession(HttpServletRequest request, CitizenAccount account) {
        request.changeSessionId();
        HttpSession authenticatedSession = request.getSession(false);
        authenticatedSession.setAttribute(SESSION_ACCOUNT_ID, Long.valueOf(account.id));
        String csrfToken = createCsrfToken();
        authenticatedSession.setAttribute(SESSION_CSRF_TOKEN, csrfToken);

        JSONObject state = new JSONObject();
        state.put("authenticated", true);
        state.put("csrfToken", csrfToken);
        state.put("account", accountDetails(account));
        return response(true, state);
    }

    private CitizenAccount getAuthenticatedAccount(HttpSession session) throws SQLException {
        if (session == null) {
            return null;
        }
        Object accountId = session.getAttribute(SESSION_ACCOUNT_ID);
        if (!(accountId instanceof Number)) {
            return null;
        }
        return findAccountById(((Number) accountId).longValue());
    }

    private CitizenAccount findAccountByPhone(String phone) throws SQLException {
        String sql = "SELECT id, phone_number, full_name, password_salt, password_hash, "
                + "password_iterations FROM pdo_citizen_account WHERE phone_number = ?";
        try (Connection conn = Config.getConnection()) {
            if (conn == null) {
                throw new IllegalStateException("Database connection unavailable");
            }
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, phone);
                try (ResultSet rs = stmt.executeQuery()) {
                    return rs.next() ? readAccount(rs) : null;
                }
            }
        }
    }

    private CitizenAccount findAccountById(long id) throws SQLException {
        String sql = "SELECT id, phone_number, full_name, password_salt, password_hash, "
                + "password_iterations FROM pdo_citizen_account WHERE id = ?";
        try (Connection conn = Config.getConnection()) {
            if (conn == null) {
                throw new IllegalStateException("Database connection unavailable");
            }
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setLong(1, id);
                try (ResultSet rs = stmt.executeQuery()) {
                    return rs.next() ? readAccount(rs) : null;
                }
            }
        }
    }

    private CitizenAccount readAccount(ResultSet rs) throws SQLException {
        return new CitizenAccount(
                rs.getLong("id"),
                rs.getString("phone_number"),
                rs.getString("full_name"),
                rs.getBytes("password_salt"),
                rs.getBytes("password_hash"),
                rs.getInt("password_iterations"));
    }

    private byte[] hashPassword(String password, byte[] salt, int iterations) throws Exception {
        char[] passwordChars = password.toCharArray();
        PBEKeySpec keySpec = new PBEKeySpec(passwordChars, salt, iterations, PASSWORD_HASH_BYTES * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(keySpec).getEncoded();
        } finally {
            keySpec.clearPassword();
            Arrays.fill(passwordChars, '\0');
        }
    }

    private String getCsrfToken(HttpSession session) {
        Object token = session.getAttribute(SESSION_CSRF_TOKEN);
        if (token instanceof String) {
            return (String) token;
        }
        String newToken = createCsrfToken();
        session.setAttribute(SESSION_CSRF_TOKEN, newToken);
        return newToken;
    }

    private String createCsrfToken() {
        byte[] token = new byte[32];
        SECURE_RANDOM.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }

    private boolean hasValidCsrfToken(HttpSession session, String providedToken) {
        if (session == null || providedToken.isEmpty()) {
            return false;
        }
        Object expectedToken = session.getAttribute(SESSION_CSRF_TOKEN);
        return expectedToken instanceof String
                && MessageDigest.isEqual(
                        ((String) expectedToken).getBytes(StandardCharsets.UTF_8),
                        providedToken.getBytes(StandardCharsets.UTF_8));
    }

    private String sha256(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            hex.append(String.format("%02x", b & 0xff));
        }
        return hex.toString();
    }

    private JSONObject readJson(HttpServletRequest request) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }
        return new JSONObject(body.toString());
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            String action = request.getParameter("action");
            JSONObject result;
            if ("session".equals(action)) {
                result = sessionState(request);
            } else if ("history".equals(action)) {
                result = accountHistory(request);
            } else {
                result = runLookup(
                        action,
                        request.getParameter("taluka") == null ? "" : request.getParameter("taluka").trim());
            }
            writeJson(response, result);
        } catch (Exception e) {
            Config.log("Citizen lookup failed: " + Config.getStackTrace(e));
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            writeJson(response, response(false, "Could not load form options"));
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        try {
            JSONObject result;
            if (request.getContentType() != null
                    && request.getContentType().toLowerCase(Locale.ROOT).startsWith("application/json")) {
                JSONObject body = readJson(request);
                result = accountAction(request, body);
            } else {
                result = createComplaint(request);
            }
            writeJson(response, result);
        } catch (IllegalArgumentException e) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            writeJson(response, response(false, e.getMessage()));
        } catch (SQLException e) {
            Config.log("Citizen complaint database error: " + Config.getStackTrace(e));
            if ("45000".equals(e.getSQLState())) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                writeJson(response, response(false, e.getMessage()));
            } else {
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                writeJson(response, response(false, "Could not complete the request. Please try again."));
            }
        } catch (Exception e) {
            Config.log("Citizen complaint request failed: " + Config.getStackTrace(e));
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            writeJson(response, response(false, "Could not complete the request. Please try again."));
        }
    }
}
