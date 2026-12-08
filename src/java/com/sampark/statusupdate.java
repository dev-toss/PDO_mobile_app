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
            String username = param(req, "username");
            if (ticketId.isEmpty()) {
                json.put("success", false);
                json.put("result", "ticketId is required");
                return json;
            }

            conn = Config.getConnection();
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

            json.put("success", true);
            json.put("result", returnedTicket);
        } catch (Exception e) {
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

        try {
            String ticketId = param(req, "ticketId");
            if (ticketId.isEmpty()) {
                json.put("success", false);
                json.put("result", "ticketId is required");
                return json;
            }

            String status = param(req, "status");
            String remarks = param(req, "remarks");
            String username = param(req, "username");
            String officerName = param(req, "officerId");
            String officerNumber = param(req, "officerNumber");
            String callerNumber = param(req, "callerNumber");
            String callerName = param(req, "callerName");
            String taluka = param(req, "taluka");
            String gramPanchayat = param(req, "grampanchayat");
            String category = param(req, "category");

            String beforeImagePath = saveNamedImage(req, ticketId, "beforeImage", "before");
            String afterImagePath = saveNamedImage(req, ticketId, "afterImage", "after");

            conn = Config.getConnection();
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
            stmt.setString(9, remarks);       // pdo_nodal_remarks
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

            json.put("success", true);
            json.put("result", returnedTicket);

        } catch (Exception e) {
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

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        setAccessControlHeaders(response);
        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");

        PrintWriter out = response.getWriter();

        String action = request.getParameter("action");
        JSONObject result = "accept".equalsIgnoreCase(action) ? runAccept(request) : runUpdate(request);

        out.print(result.toString());
    }
}