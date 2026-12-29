/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/JSP_Servlet/Servlet.java to edit this template
 */
package com.sampark;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

public class FileDownload extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String fileId = req.getParameter("link");
        if (fileId == null || fileId.isEmpty()) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Missing fileId");
            return;
        }

        if (fileId.contains("..")) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid path");
            return;
        }

        if ("EE".equalsIgnoreCase(OfficerAuthServlet.sessionRole(req))
                && !isRwsAttachment(fileId)) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN,
                    "EE monitoring is restricted to Rural Drinking Water complaints");
            return;
        }

        String basePath = Config.Upload_path;
        if (basePath == null || basePath.isEmpty()) {
            resp.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Upload path not configured");
            return;
        }

        File file = new File(basePath, fileId);
        if (!file.exists()) {
            resp.sendError(HttpServletResponse.SC_NOT_FOUND, "File does not exist");
            return;
        }

        String contentType = Files.probeContentType(file.toPath());
        String name = file.getName().toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".m4a") || name.endsWith(".mp4")) contentType = "audio/mp4";
        else if (name.endsWith(".mp3")) contentType = "audio/mpeg";
        else if (name.endsWith(".wav")) contentType = "audio/wav";
        else if (name.endsWith(".ogg")) contentType = "audio/ogg";
        else if (name.endsWith(".webm")) contentType = "audio/webm";
        else if (name.endsWith(".3gp")) contentType = "audio/3gpp";
        resp.setContentType(contentType != null ? contentType : "application/octet-stream");
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Content-Disposition", "inline; filename=\"" + file.getName() + "\"");
        resp.setContentLengthLong(file.length());
        try (FileInputStream in = new FileInputStream(file); OutputStream out = resp.getOutputStream()) {
            byte[] buffer = new byte[4096];
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
            }
        }
    }

    private boolean isRwsAttachment(String fileId) throws IOException {
        int separator = fileId.indexOf('/');
        if (separator <= 0) return false;
        String ticketId = fileId.substring(0, separator);
        try (Connection connection = Config.getConnection()) {
            if (connection == null) return false;
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM pdo_crm_data WHERE pdo_ticket_id = ? "
                    + "AND LOWER(TRIM(issue_category)) LIKE '%rural drinking water%'")) {
                statement.setString(1, ticketId);
                try (ResultSet rows = statement.executeQuery()) {
                    return rows.next() && rows.getInt(1) > 0;
                }
            }
        } catch (Exception error) {
            Config.log("EE attachment scope check failed: " + error.getMessage());
            return false;
        }
    }
}
