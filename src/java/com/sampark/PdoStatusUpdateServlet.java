package com.sampark;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;

import org.json.JSONObject;

@WebServlet("/nodal/status-update")
@MultipartConfig(
        maxFileSize = 10 * 1024 * 1024, // 10MB per file
        maxRequestSize = 50 * 1024 * 1024 // 50MB total
)
public class PdoStatusUpdateServlet extends HttpServlet {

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

    private String param(HttpServletRequest req, String name) throws IOException, ServletException {
        String v = req.getParameter(name);
        return v == null ? "" : v.trim();
    }

    /**
     * Saves every "attachments" Part under Config.Upload_path/<ticketId>/,
     * matching the layout AttachmentServlet expects (it does `new
     * File(Config.Upload_path, path)` where path is e.g. "TKT-.../file.png").
     * Returns a comma-separated list of ticketId-relative paths to persist in
     * pdo_file_paths, so each entry can later be served via
     * AttachmentServlet?path=<entry>.
     */
    private String saveAttachments(HttpServletRequest req, String ticketId) throws IOException, ServletException {
        Collection<Part> parts = req.getParts();
        List<String> savedPaths = new ArrayList<>();

        File ticketDir = new File(Config.Upload_path, ticketId);
        Config.log("ATTACHMENT DEBUG: Config.Upload_path=[" + Config.Upload_path + "] resolvedDir=["
                + ticketDir.getAbsolutePath() + "]");

        if (!ticketDir.exists()) {
            boolean created = ticketDir.mkdirs();
            Config.log("ATTACHMENT DEBUG: mkdirs() on [" + ticketDir.getAbsolutePath() + "] returned " + created);
            if (!created && !ticketDir.exists()) {
                throw new IOException("Could not create upload directory: " + ticketDir.getAbsolutePath());
            }
        }

        for (Part part : parts) {
            if (!"attachments".equals(part.getName())) {
                continue;
            }
            String submittedName = extractFileName(part);
            if (submittedName == null || submittedName.isEmpty()) {
                continue; // empty file input, nothing selected
            }

            String safeName = UUID.randomUUID().toString().substring(0, 8)
                    + "_" + submittedName.replaceAll("[^a-zA-Z0-9._-]", "_");

            try (InputStream in = part.getInputStream()) {
                Files.copy(in, Paths.get(ticketDir.getAbsolutePath(), safeName));
            }

            // relative to Config.Upload_path, e.g. "TKT-123/abcd1234_photo.png"
            savedPaths.add(ticketId + "/" + safeName);
        }

        return String.join(",", savedPaths);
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

    private JSONObject runUpdate(HttpServletRequest req) {
        JSONObject json = new JSONObject();
        Connection conn = null;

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
            String officerName = param(req, "officerId");       // selected "PDO EXCE" name
            String officerNumber = param(req, "officerNumber"); // that officer's mobile
            String callerNumber = param(req, "callerNumber");
            String callerName = param(req, "callerName");
            String taluka = param(req, "taluka");
            String gramPanchayat = param(req, "grampanchayat");
            String category = param(req, "category");

            String fileNames = saveAttachments(req, ticketId);

            // Parameter order MUST match sp_data_update exactly:
            // (ticket_id, caller_number, agent_number, caller_name, taluka,
            //  gram_panchayat, complaint_remarks, pdo_assigned, pdo_remarks,
            //  complaint_status, modified_by, category, mobile_number, file_names)
            conn = Config.getConnection();
            CallableStatement stmt = conn.prepareCall(
                    "call sp_data_update(?,?,?,?,?,?,?,?,?,?,?,?,?,?)");

            stmt.setString(1, ticketId);
            stmt.setString(2, callerNumber);
            stmt.setString(3, "");            // agent_number: not changed from this modal
            stmt.setString(4, callerName);
            stmt.setString(5, taluka);
            stmt.setString(6, gramPanchayat);
            stmt.setString(7, "");            // complaint_remarks: leave original untouched
            stmt.setString(8, officerName);   // pdo_pdo_assigned
            stmt.setString(9, remarks);       // pdo_pdo_remarks: this modal's remarks
            stmt.setString(10, status);       // pdo_complaint_status
            stmt.setString(11, username.isEmpty() ? "test" : username); // pdo_last_modified_by
            stmt.setString(12, category);
            stmt.setString(13, officerNumber); // pdo_pdo_mobile_number
            stmt.setString(14, fileNames);

            Config.log("Executing status update: " + stmt.toString());

            ResultSet rs = stmt.executeQuery(); // procedure ends with a SELECT
            String returnedTicket = ticketId;
            if (rs.next()) {
                returnedTicket = rs.getString("ticket_id");
            }
            rs.close();
            stmt.close();

            json.put("success", true);
            json.put("result", returnedTicket);

        } catch (Exception e) {
            json.put("success", false);
            json.put("result", e.getMessage());
            Config.log("ERROR ON status update: " + Config.getStackTrace(e));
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
        JSONObject result = runUpdate(request);
        out.print(result.toString());
    }
}
