package com.sampark;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;

import org.json.JSONObject;

@WebServlet("/pdo/status-update")
@MultipartConfig(
        maxFileSize = 10 * 1024 * 1024,   // 10MB per file
        maxRequestSize = 25 * 1024 * 1024 // 25MB total (2 images max now)
)
public class statusupdate extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final long MAX_PHOTO_BYTES = 200L * 1024L;

    private void setAccessControlHeaders(HttpServletResponse resp) {
        resp.setHeader("Access-Control-Allow-Origin", "*");
        resp.setHeader("Access-Control-Allow-Methods", "*");
        resp.setHeader("Access-Control-Allow-Headers", "*");
    }

    @Override
    protected void doOptions(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        setAccessControlHeaders(resp);
    }

    private String param(HttpServletRequest req, String name) throws IOException, ServletException {
        String v = req.getParameter(name);
        return v == null ? "" : v.trim();
    }

    private String extractFileName(Part part) {
        String contentDisp = part.getHeader("content-disposition");
        if (contentDisp == null) {
            return null;
        }
        for (String token : contentDisp.split(";")) {
            token = token.trim();
            if (token.startsWith("filename")) {
                String fileName = token.substring(token.indexOf('=') + 1).trim().replace("\"", "");
                int lastSlash = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
                return lastSlash >= 0 ? fileName.substring(lastSlash + 1) : fileName;
            }
        }
        return null;
    }

    private String saveNamedImage(HttpServletRequest req, String ticketId, String partName, String tag)
            throws IOException, ServletException {

        Part part = req.getPart(partName);
        if (part == null || part.getSize() == 0) {
            return "";
        }
        if (part.getSize() > MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("Each photo must be 200 KB or smaller");
        }
        String type = CitizenComplaintServlet.detectMediaType(part);
        if (type == null || !type.startsWith("image/")) {
            throw new IllegalArgumentException("Select a JPEG, PNG or WebP photo.");
        }

        String submittedName = extractFileName(part);
        if (submittedName == null || submittedName.isEmpty()) {
            return "";
        }

        File ticketDir = new File(Config.Upload_path, ticketId);
        if (!ticketDir.exists()) {
            boolean created = ticketDir.mkdirs();
            Config.log("ATTACHMENT DEBUG: mkdirs() on [" + ticketDir.getAbsolutePath() + "] returned " + created);
            if (!created && !ticketDir.exists()) {
                throw new IOException("Could not create upload directory: " + ticketDir.getAbsolutePath());
            }
        }

        String safeName = tag + "_" + UUID.randomUUID().toString().substring(0, 8)
                + "_" + submittedName.replaceAll("[^a-zA-Z0-9._-]", "_");

        try (InputStream in = part.getInputStream()) {
            Files.copy(in, Paths.get(ticketDir.getAbsolutePath(), safeName));
        }

        return ticketId + "/" + safeName;
    }

    private JSONObject runAccept(HttpServletRequest req) {
        JSONObject json = new JSONObject();
        Connection conn = null;
        try {
            String ticketId = param(req, "ticketId");
            String username = OfficerAuthServlet.identityOrRequestValue(
                    req, param(req, "username"));
            if (ticketId.isEmpty()) {
                json.put("success", false);
                json.put("result", "ticketId is required");
                return json;
            }

            conn = Config.getConnection();
            if (!MobileComplaintWorkflow.canWorkTicket(conn, ticketId,
                    OfficerAuthServlet.sessionRole(req), username)) {
                throw new IllegalStateException("Sign in as the officer assigned to this ticket.");
            }
            conn.setAutoCommit(false);
            // The compatibility procedure checks the acceptance date only. Serialize
            // manual acceptance so a retry cannot record a second acceptance.
            try (PreparedStatement lock = conn.prepareStatement(
                    "SELECT pdo_current_status FROM pdo_crm_data WHERE pdo_ticket_id=? "
                    + "AND pdo_pdo_mobile_number=? AND pdo_accepted_date IS NULL FOR UPDATE")) {
                lock.setString(1, ticketId);
                lock.setString(2, username);
                try (ResultSet rows = lock.executeQuery()) {
                    if (!rows.next() || (isCitizenTicket(conn, ticketId)
                            && !MobileComplaintWorkflow.RECEIVED.equals(rows.getString(1)))) {
                        throw new IllegalStateException("Ticket is not awaiting acceptance.");
                    }
                }
            }
            CallableStatement stmt = conn.prepareCall("call sp_pdo_accept_ticket(?,?)");
            stmt.setString(1, ticketId);
            stmt.setString(2, username.isEmpty() ? "test" : username);

            ResultSet rs = stmt.executeQuery();
            String returnedTicket = ticketId;
            if (rs.next()) {
                returnedTicket = rs.getString("ticket_id");
            }
            rs.close();
            stmt.close();
            if (!"PDO_RESOLUTION_PENDING".equals(TicketAudit.status(conn, ticketId))) {
                throw new IllegalStateException("Ticket could not be accepted");
            }
            TicketAudit.record(conn, ticketId, "PDO_ACCEPTED", username,
                    "PDO_ACCEPTANCE_PENDING", "PDO_RESOLUTION_PENDING", null, null);
            conn.commit();

            json.put("success", true);
            json.put("result", returnedTicket);
        } catch (Exception e) {
            if (conn != null) try { conn.rollback(); } catch (Exception ignored) {}
            json.put("success", false);
            json.put("result", e.getMessage());
            Config.log("ERROR ON ticket accept: " + Config.getStackTrace(e));
        } finally {
            if (conn != null) {
                try { conn.close(); } catch (Exception ignored) {}
            }
        }
        return json;
    }

    private JSONObject runUpdate(HttpServletRequest req) {
        JSONObject json = new JSONObject();
        Connection conn = null;
        String beforeImagePath = "";
        String afterImagePath = "";

        try {
            String ticketId = param(req, "ticketId");
            if (ticketId.isEmpty()) {
                json.put("success", false);
                json.put("result", "ticketId is required");
                return json;
            }

            String status = param(req, "status");
            String remarks = param(req, "remarks");
            String username = OfficerAuthServlet.identityOrRequestValue(
                    req, param(req, "username"));
            String officerName = param(req, "officerId");
            String officerNumber = param(req, "officerNumber");
            String callerNumber = param(req, "callerNumber");
            String callerName = param(req, "callerName");
            String taluka = param(req, "taluka");
            String gramPanchayat = param(req, "grampanchayat");
            String category = param(req, "category");

            conn = Config.getConnection();
            boolean mobile = isCitizenTicket(conn, ticketId);
            String priorStatus = currentStatus(conn, ticketId);
            if (mobile) {
                if (!MobileComplaintWorkflow.canWorkTicket(conn, ticketId,
                        OfficerAuthServlet.sessionRole(req), username)) {
                    throw new IllegalStateException("Sign in as the officer assigned to this ticket.");
                }
                MobileComplaintWorkflow.nextStatus(priorStatus, status);
                beforeImagePath = saveNamedImage(req, ticketId, "beforeImage", "before");
                afterImagePath = saveNamedImage(req, ticketId, "afterImage", "after");
                conn.setAutoCommit(false);
                if (!"In Process".equals(status)) {
                    requirePhotos(conn, ticketId, priorStatus, status, beforeImagePath, afterImagePath);
                }
                MobileComplaintWorkflow.update(conn, ticketId, username, priorStatus, status,
                        remarks, beforeImagePath, afterImagePath);
                conn.commit();
                return new JSONObject().put("success", true).put("result", ticketId);
            }

            if (!"Resolved".equals(status) && !"Resolved_Reworked".equals(status)) {
                throw new IllegalArgumentException("Unsupported legacy ticket update.");
            }
            beforeImagePath = saveNamedImage(req, ticketId, "beforeImage", "before");
            afterImagePath = saveNamedImage(req, ticketId, "afterImage", "after");

            conn.setAutoCommit(false);
            requirePhotos(conn, ticketId, priorStatus, status, beforeImagePath, afterImagePath);
            CallableStatement stmt = conn.prepareCall(
                    "call sp_pdo_data_update(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)");

            stmt.setString(1, ticketId);
            stmt.setString(2, callerNumber);
            stmt.setString(3, "");            // agent_number: not changed from this modal
            stmt.setString(4, callerName);
            stmt.setString(5, taluka);
            stmt.setString(6, gramPanchayat);
            stmt.setString(7, "");            // complaint_remarks: leave original untouched
            stmt.setString(8, officerName);   // pdo_pdo_assigned
            stmt.setString(9, remarks);       // PDO work remarks
            stmt.setString(10, status);
            stmt.setString(11, username.isEmpty() ? "test" : username);
            stmt.setString(12, category);
            stmt.setString(13, officerNumber);
            stmt.setString(14, beforeImagePath);
            stmt.setString(15, afterImagePath);

            Config.log("Executing status update: " + stmt.toString());

            ResultSet rs = stmt.executeQuery();
            String returnedTicket = ticketId;
            if (rs.next()) {
                returnedTicket = rs.getString("ticket_id");
            }
            rs.close();
            stmt.close();

            String newStatus = TicketAudit.status(conn, ticketId);
            if (!afterImagePath.isEmpty()) {
                TicketAudit.record(conn, ticketId, "AFTER_PHOTO_UPLOADED", username,
                        priorStatus, priorStatus, "AFTER", afterImagePath);
            }
            TicketAudit.record(conn, ticketId, "PDO_RESOLUTION_SUBMITTED", username,
                    priorStatus, newStatus, null, null);
            conn.commit();

            json.put("success", true);
            json.put("result", returnedTicket);

        } catch (Exception e) {
            if (conn != null) try { conn.rollback(); } catch (Exception ignored) {}
            for (String path : new String[] {beforeImagePath, afterImagePath}) {
                if (!path.isEmpty()) try {
                    Files.deleteIfExists(Paths.get(Config.Upload_path, path));
                } catch (IOException ignored) {}
            }
            json.put("success", false);
            json.put("result", e.getMessage());
            Config.log("ERROR ON status update: " + Config.getStackTrace(e));
        } finally {
            if (conn != null) {
                try { conn.close(); } catch (Exception ignored) {}
            }
        }

        return json;
    }

    private String currentStatus(Connection conn, String ticketId) throws Exception {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT pdo_current_status FROM pdo_crm_data WHERE pdo_ticket_id = ?")) {
            stmt.setString(1, ticketId);
            try (ResultSet rows = stmt.executeQuery()) {
                return rows.next() ? rows.getString(1) : "";
            }
        }
    }

    private JSONObject evidenceState(Connection conn, String ticketId, String status, boolean lock)
            throws Exception {
        String column = "PDO_REWORK_PENDING".equals(status)
                ? "pdo_before_image_path_2" : "pdo_before_image_path";
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT " + column + ", pdo_submission_source, pdo_file_paths "
                + "FROM pdo_crm_data WHERE pdo_ticket_id = ?" + (lock ? " FOR UPDATE" : ""))) {
            stmt.setString(1, ticketId);
            try (ResultSet rows = stmt.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Ticket not found.");
                String before = rows.getString(1);
                String paths = rows.getString(3);
                boolean required = "CITIZEN".equalsIgnoreCase(rows.getString(2)) && paths != null
                        && paths.matches("(?is).*\\.(?:jpe?g|png|webp)\\s*(?:,.*)?");
                return new JSONObject().put("beforePath", before == null ? "" : before.trim())
                        .put("photosRequired", required);
            }
        }
    }

    private void requirePhotos(Connection conn, String ticketId, String status, String choice,
            String before, String after) throws Exception {
        JSONObject evidence = evidenceState(conn, ticketId, status, true);
        boolean hasBefore = !before.isEmpty() || !evidence.getString("beforePath").isEmpty();
        boolean hasAfter = !after.isEmpty();
        if ("Not Applicable".equals(choice)) {
            if (hasBefore && hasAfter) {
                throw new IllegalArgumentException(
                        "Not Applicable allows zero or one proof photo. Remove one selected photo.");
            }
            return;
        }
        if (!evidence.getBoolean("photosRequired")) return;
        if (!hasBefore || !hasAfter) {
            throw new IllegalArgumentException(
                    "The citizen attached a photo. Both before and after photos are required.");
        }
    }

    private JSONObject runState(HttpServletRequest req) {
        try (Connection conn = Config.getConnection()) {
            String ticketId = param(req, "ticketId");
            String status = currentStatus(conn, ticketId);
            return evidenceState(conn, ticketId, status, false).put("success", true)
                    .put("mobile", isCitizenTicket(conn, ticketId))
                    .put("status", status);
        } catch (Exception error) {
            return new JSONObject().put("success", false).put("result", "Could not load evidence state");
        }
    }

    private JSONObject runSaveBefore(HttpServletRequest req) {
        Connection conn = null;
        String path = "";
        try {
            String ticketId = param(req, "ticketId");
            String username = OfficerAuthServlet.identityOrRequestValue(
                    req, param(req, "username"));
            conn = Config.getConnection();
            conn.setAutoCommit(false);
            String status = currentStatus(conn, ticketId);
            if (!MobileComplaintWorkflow.canWorkTicket(conn, ticketId,
                    OfficerAuthServlet.sessionRole(req), username)
                    || !isCitizenTicket(conn, ticketId)
                    || !(MobileComplaintWorkflow.ACCEPTED.equals(status)
                    || MobileComplaintWorkflow.IN_PROCESS.equals(status)
                    || "PDO_REWORK_PENDING".equals(status))) {
                throw new IllegalArgumentException("This mobile ticket must be accepted before saving evidence");
            }
            if (req.getPart("beforeImage") == null || req.getPart("beforeImage").getSize() == 0) {
                throw new IllegalArgumentException("Take a before photo first");
            }
            path = saveNamedImage(req, ticketId, "beforeImage", "before");
            if (path.isEmpty()) throw new IllegalArgumentException("Before photo could not be saved");
            boolean rework = "PDO_REWORK_PENDING".equals(status);
            String column = rework ? "pdo_before_image_path_2" : "pdo_before_image_path";
            String dateColumn = rework ? "pdo_before_image_captured_at_2" : "pdo_before_image_captured_at";
            try (PreparedStatement stmt = conn.prepareStatement(
                    "UPDATE pdo_crm_data SET " + column + " = ?, " + dateColumn
                    + " = NOW(), pdo_last_modified_at = NOW() WHERE pdo_ticket_id = ?"
                    + " AND pdo_current_status = ? AND pdo_pdo_mobile_number = ?")) {
                stmt.setString(1, path);
                stmt.setString(2, ticketId);
                stmt.setString(3, status);
                stmt.setString(4, username);
                if (stmt.executeUpdate() != 1) throw new IllegalStateException("Ticket changed while saving photo");
            }
            TicketAudit.record(conn, ticketId, "BEFORE_PHOTO_UPLOADED", username,
                    status, status, "BEFORE", path);
            conn.commit();
            return new JSONObject().put("success", true).put("beforePath", path);
        } catch (Exception error) {
            if (conn != null) try { conn.rollback(); } catch (Exception ignored) {}
            if (!path.isEmpty()) try {
                Files.deleteIfExists(Paths.get(Config.Upload_path, path));
            } catch (IOException ignored) {}
            return new JSONObject().put("success", false).put("result", error.getMessage());
        } finally {
            if (conn != null) try { conn.close(); } catch (Exception ignored) {}
        }
    }

    private boolean isCitizenTicket(Connection conn, String ticketId) throws Exception {
        return MobileComplaintWorkflow.applies(conn, ticketId);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        setAccessControlHeaders(response);
        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");

        PrintWriter out = response.getWriter();

        String action = request.getParameter("action");
        JSONObject result = "accept".equalsIgnoreCase(action) ? runAccept(request)
                : "state".equalsIgnoreCase(action) ? runState(request)
                : "saveBefore".equalsIgnoreCase(action) ? runSaveBefore(request)
                : runUpdate(request);

        out.print(result.toString());
    }
}
