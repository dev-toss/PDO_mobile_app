package com.sampark;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.stream.Collectors;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.json.JSONObject;

@WebServlet("/eo/review-action")
public class EoReviewActionServlet extends HttpServlet {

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

    private JSONObject readJsonBody(HttpServletRequest req) throws IOException {
        try (BufferedReader reader = req.getReader()) {
            String body = reader.lines().collect(Collectors.joining(System.lineSeparator()));
            return new JSONObject(body.isEmpty() ? "{}" : body);
        }
    }

    private JSONObject runReviewAction(HttpServletRequest req) {
        JSONObject json = new JSONObject();
        Connection conn = null;

        try {
            JSONObject body = readJsonBody(req);

            String ticketId = body.optString("ticketId", "").trim();
            String decision = body.optString("decision", "").trim();
            String remarks = body.optString("remarks", "").trim();
            String username = OfficerAuthServlet.identityOrRequestValue(
                    req, body.optString("username", "").trim());

            if (ticketId.isEmpty()) {
                json.put("success", false);
                json.put("result", "ticketId is required");
                return json;
            }
            if (decision.isEmpty()) {
                json.put("success", false);
                json.put("result", "decision is required");
                return json;
            }

            conn = Config.getConnection();
            conn.setAutoCommit(false);
            if (MobileComplaintWorkflow.applies(conn, ticketId)) {
                String reviewerRole = OfficerAuthServlet.sessionRole(req);
                if (!MobileComplaintWorkflow.canReviewTicket(conn, ticketId, reviewerRole, username)) {
                    throw new IllegalStateException("Sign in as the assigned reviewer.");
                }
                boolean approve = "Approve".equals(decision);
                if (!approve && (!"Reject".equals(decision) || remarks.isEmpty())) {
                    throw new IllegalArgumentException("Enter remarks when returning a ticket to the assigned officer.");
                }
                String message = MobileComplaintWorkflow.review(conn, ticketId, username, remarks,
                        approve, reviewerRole);
                conn.commit();
                return json.put("success", true).put("result", message);
            }
            String sessionReviewerRole = OfficerAuthServlet.sessionRole(req);
            if ("AEE".equals(sessionReviewerRole)
                    || "AD-NREGA".equals(sessionReviewerRole)
                    || "AD-PR".equals(sessionReviewerRole)) {
                throw new IllegalStateException("This reviewer is restricted to direct routed complaints.");
            }
            String previousStatus = TicketAudit.status(conn, ticketId);
            CallableStatement stmt = conn.prepareCall("call sp_eo_review_action(?,?,?,?)");

            stmt.setString(1, ticketId);
            stmt.setString(2, decision);
            stmt.setString(3, remarks);
            stmt.setString(4, username.isEmpty() ? "test" : username);

            Config.log("Executing EO review action: " + stmt.toString());

            ResultSet rs = stmt.executeQuery();
            String message = ticketId;
            if (rs.next()) {
                message = rs.getString("message");
            }
            rs.close();
            stmt.close();
            String newStatus = TicketAudit.status(conn, ticketId);
            if (!previousStatus.equals(newStatus)) {
                TicketAudit.record(conn, ticketId, "Approve".equalsIgnoreCase(decision)
                        ? "EO_APPROVED" : "EO_REJECTED", username,
                        previousStatus, newStatus, null, null);
            }
            conn.commit();

            json.put("success", true);
            json.put("result", message);

        } catch (Exception e) {
            if (conn != null) try { conn.rollback(); } catch (Exception ignored) {}
            json.put("success", false);
            json.put("result", e.getMessage());
            Config.log("ERROR ON EO review action: " + Config.getStackTrace(e));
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
        JSONObject result = runReviewAction(request);
        out.print(result.toString());
    }
}
