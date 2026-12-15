package com.sampark;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.sql.CallableStatement;
import java.sql.Connection;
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

/**
 * Handles the CEO Dashboard "Upload Report" action. The dashboard JS posts
 * multipart/form-data to "ceo/upload-action" (see UPLOAD_URL in the CEO
 * dashboard HTML) with fields: ticketId, remarks, username, file
 *
 * This servlet was previously missing entirely, which is why clicking "Upload &
 * Close" returned a 404 — there was nothing mapped to that path.
 */
@WebServlet("/ceo/upload-action")
@MultipartConfig(
        maxFileSize = 10 * 1024 * 1024, // 10 MB per file
        maxRequestSize = 15 * 1024 * 1024 // 15 MB total request
)
public class CeoUploadActionServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private void setAccessControlHeaders(HttpServletResponse resp) {
        resp.setHeader("Access-Control-Allow-Origin", "*");
        resp.setHeader("Access-Control-Allow-Methods", "*");
        resp.setHeader("Access-Control-Allow-Headers", "*");
    }

    @Override
    protected void doOptions(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        setAccessControlHeaders(resp);
    }

    // ---- helpers to read plain text fields out of a multipart request ----
    // FIXED: InputStream.readAllBytes() is Java 9+ only and fails to compile
    // on Java 8 toolchains. Replaced with a manual buffered read loop that
    // does the exact same thing (matches the pattern already used for file
    // parts elsewhere in this codebase, e.g. statusupdate.java).
    private String getPartValue(HttpServletRequest req, String name) throws IOException, ServletException {
        Part part = req.getPart(name);
        if (part == null) {
            return "";
        }
        try (InputStream is = part.getInputStream()) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] data = new byte[4096];
            int nRead;
            while ((nRead = is.read(data, 0, data.length)) != -1) {
                buffer.write(data, 0, nRead);
            }
            return new String(buffer.toByteArray(), "UTF-8").trim();
        }
    }

    private String extractFileName(Part part) {
        String header = part.getHeader("content-disposition");
        if (header == null) {
            return null;
        }
        for (String token : header.split(";")) {
            token = token.trim();
            if (token.startsWith("filename")) {
                return token.substring(token.indexOf('=') + 1).trim().replace("\"", "");
            }
        }
        return null;
    }

    // CHANGED: now takes ticketId and saves into the same per-ticket folder
    // used for beforeImage/afterImage in statusupdate.java
    // (Config.Upload_path/<ticketId>/...) instead of a separate
    // ceo_reports/yyyy/MM/dd/ tree, so all attachments for a ticket live together.
    private String saveUploadedFile(HttpServletRequest req, String ticketId, Part filePart) throws IOException {
        String originalName = extractFileName(filePart);
        if (originalName == null || originalName.isEmpty()) {
            return null;
        }

        File ticketDir = new File(Config.Upload_path, ticketId);
        if (!ticketDir.exists()) {
            boolean created = ticketDir.mkdirs();
            Config.log("CEO UPLOAD DEBUG: mkdirs() on [" + ticketDir.getAbsolutePath() + "] returned " + created);
            if (!created && !ticketDir.exists()) {
                throw new IOException("Could not create upload directory: " + ticketDir.getAbsolutePath());
            }
        }

        String safeName = "report_" + UUID.randomUUID().toString().substring(0, 8)
                + "_" + originalName.replaceAll("[^a-zA-Z0-9._-]", "_");

        File targetFile = new File(ticketDir, safeName);

        try (InputStream is = filePart.getInputStream(); FileOutputStream fos = new FileOutputStream(targetFile)) {
            byte[] buffer = new byte[8192];
            int len;
            while ((len = is.read(buffer)) != -1) {
                fos.write(buffer, 0, len);
            }
        }

        return ticketId + "/" + safeName;
    }

    private JSONObject runUploadAction(HttpServletRequest req) {
        JSONObject json = new JSONObject();
        Connection conn = null;

        try {
            String ticketId = getPartValue(req, "ticketId");
            String remarks = getPartValue(req, "remarks");
            String username = OfficerAuthServlet.identityOrRequestValue(
                    req, getPartValue(req, "username"));

            if (ticketId.isEmpty()) {
                json.put("success", false);
                json.put("result", "ticketId is required");
                return json;
            }

            Part filePart = req.getPart("file");
            if (filePart == null || filePart.getSize() <= 0) {
                json.put("success", false);
                json.put("result", "report file is required");
                return json;
            }

            String storedPath = saveUploadedFile(req, ticketId, filePart);
            if (storedPath == null) {
                json.put("success", false);
                json.put("result", "failed to save uploaded file");
                return json;
            }

            conn = Config.getConnection();
            conn.setAutoCommit(false);
            CallableStatement stmt = conn.prepareCall("call sp_ceo_upload_action(?,?,?,?)");
            stmt.setString(1, ticketId);
            stmt.setString(2, storedPath);
            stmt.setString(3, remarks);
            stmt.setString(4, username.isEmpty() ? "test" : username);

            Config.log("Executing CEO upload action: " + stmt.toString());

            ResultSet rs = stmt.executeQuery();
            boolean ok = false;
            String message = ticketId;
            if (rs.next()) {
                ok = rs.getInt("success") == 1;
                message = rs.getString("message");
            }
            rs.close();
            stmt.close();
            if (ok) {
                TicketAudit.record(conn, ticketId, "CEO_REPORT_UPLOADED", username,
                        "CEO_REVIEW_PENDING", "CEO_ACTION_TAKEN", "REPORT", storedPath);
            }
            conn.commit();

            json.put("success", ok);
            json.put("result", message);
        } catch (Exception e) {
            if (conn != null) try { conn.rollback(); } catch (Exception ignored) {}
            json.put("success", false);
            json.put("result", e.getMessage());
            Config.log("ERROR ON CEO upload action: " + Config.getStackTrace(e));
        } finally {
            if (conn != null) {
                try {
                    conn.close();
                } catch (Exception ignored) {
                }
            }
        }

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
        JSONObject result = runUploadAction(request);
        out.print(result.toString());
    }
}
