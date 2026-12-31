package com.sampark;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.json.JSONArray;
import org.json.JSONObject;

public class Api extends HttpServlet {

    private static final long serialVersionUID = 1L;
    // The full detail procedure also returns internal account and token fields.
    private static final Set<String> MONITOR_DETAIL_FIELDS = new HashSet<>(Arrays.asList(
            "pdo_ticket_id", "pdo_caller_number", "issue_category", "pdo_taluka",
            "pdo_gram_panchayat", "pdo_current_status", "pdo_created_by", "pdo_complaint_remarks",
            "pdo_pdo_remark", "pdo_file_paths", "pdo_before_image_path", "pdo_after_image_path",
            "pdo_before_image_path_2", "pdo_after_image_path_2", "pdo_ceo_file_path"));

    public JSONObject getDynamicProcedureData(HttpServletRequest request, JSONObject recvRequest) {
        JSONObject json = new JSONObject();
        JSONArray list = new JSONArray();
        Connection conn = null;

        try {
            JSONArray params = recvRequest.getJSONArray("procedure_param");
            String procedureName = recvRequest.getString("procedure_name");
            String role = OfficerAuthServlet.sessionRole(request);
            boolean monitor = OfficerRoles.isMonitor(role);
            boolean categoryScoped = monitor || "AEE".equalsIgnoreCase(role);
            if (role != null && !OfficerAuthFilter.procedureAllowed(role, procedureName)) {
                return new JSONObject().put("success", false).put("result", "Not authorized for this operation");
            }
            if (monitor && "sp_fetchdropdowns".equalsIgnoreCase(procedureName)
                    && !"category".equalsIgnoreCase(params.optString(0, ""))) {
                return new JSONObject().put("success", false).put("result", "Only category lookup is available");
            }
            if (role != null) {
                String identity = OfficerAuthServlet.dashboardIdentity(request);
                int identityIndex = identityParameterIndex(procedureName);
                if (identityIndex >= 0 && identityIndex < params.length()) {
                    params.put(identityIndex, identity);
                }
            }

            StringBuilder paramBuilder = new StringBuilder();
            for (int index = 0; index < params.length(); ++index) {
                if (index > 0) {
                    paramBuilder.append(",");
                }
                paramBuilder.append("?");
            }
            String paramString = paramBuilder.toString();

            String sql = "call " + procedureName + "(" + paramString + ")";
            boolean detail = monitor && "sp_data_ceo_fetch".equalsIgnoreCase(procedureName);
            if (detail) {
                // The dashboard supplies the ticket in the second slot, with no other filters.
                if (params.length() != 3) return new JSONObject().put("success", false)
                        .put("result", "Invalid ticket detail request");
                params.put(0, "");
                params.put(2, "");
            }
            conn = Config.getConnection();
            if (detail || (categoryScoped && "sp_ticket_history".equalsIgnoreCase(procedureName))) {
                String ticketId = params.optString(detail ? 1 : 0, "");
                if (!MobileComplaintWorkflow.canViewScopedTicket(conn, role, ticketId)) {
                    conn.close();
                    conn = null;
                    return new JSONObject().put("success", false)
                            .put("result", "This ticket is outside your permitted categories");
                }
            }
            PreparedStatement stmt = conn.prepareCall(sql);

            for (int index = 0; index < params.length(); ++index) {
                stmt.setString(index + 1, params.getString(index));
            }

            Config.log("Executing: " + stmt.toString());

            ResultSet rs = stmt.executeQuery();
            ResultSetMetaData rsmd = rs.getMetaData();
            JSONArray colArray = new JSONArray();
            int[] selectedColumns = new int[rsmd.getColumnCount()];
            for (int i = 1; i <= rsmd.getColumnCount(); ++i) {
                if (detail && !MONITOR_DETAIL_FIELDS.contains(rsmd.getColumnLabel(i))) continue;
                selectedColumns[colArray.length()] = i;
                colArray.put(rsmd.getColumnLabel(i));
            }

            while (rs.next()) {
                if (detail && !params.getString(1).equals(rs.getString("pdo_ticket_id"))) continue;
                JSONArray colDataArray = new JSONArray();
                for (int i = 0; i < colArray.length(); ++i) {
                    String colData = rs.getString(selectedColumns[i]);
                    colDataArray.put(colData == null ? "" : colData);
                }
                list.put(colDataArray);
            }

            rs.close();
            stmt.close();

            if (categoryScoped) {
                if (isCeoDataProcedure(procedureName) || isEoDataProcedure(procedureName)) {
                    list = scopedRows(role, list, categoryIndex(colArray));
                } else if ("sp_fetchdropdowns".equalsIgnoreCase(procedureName)
                        && params.length() > 0
                        && "category".equalsIgnoreCase(params.optString(0, ""))) {
                    list = scopedRows(role, list, 0);
                }
            }

            if (isCeoDataProcedure(procedureName) && !OfficerRoles.isNonWaterMonitor(role)) {
                enrichRwsOfficerFields(conn, colArray, list);
            }

            if ("sp_data_pdo_rtm".equalsIgnoreCase(procedureName)
                    || "sp_data_eo_rtm".equalsIgnoreCase(procedureName)
                    || "sp_data_ceo_rtm".equalsIgnoreCase(procedureName)) {
                boolean includeReviewOverdue = "AEE".equalsIgnoreCase(role)
                        || "AD-NREGA".equalsIgnoreCase(role)
                        || "AD-PR".equalsIgnoreCase(role)
                        || monitor || "CEO".equalsIgnoreCase(role);
                DashboardOverdue.applyWorkflow(conn, colArray, list, procedureName, includeReviewOverdue);
            }

            JSONObject finalData = new JSONObject();
            finalData.put("columns", colArray);
            finalData.put("rows", list);

            json.put("success", true);
            json.put("result", finalData);

            conn.close();
        } catch (Exception e) {
            json.put("success", false);
            json.put("result", e.getMessage());

            if (conn != null) {
                try {
                    conn.close();
                } catch (Exception ignored) {
                }
            }

            Config.log("ERROR ON Getting Procedure DATA " + Config.getStackTrace(e));
        }

        return json;
    }

    private static boolean isCeoDataProcedure(String procedureName) {
        return "sp_data_ceo_rtm".equalsIgnoreCase(procedureName)
                || "sp_data_ceo_fetch".equalsIgnoreCase(procedureName);
    }

    private static boolean isEoDataProcedure(String procedureName) {
        return "sp_data_eo_rtm".equalsIgnoreCase(procedureName)
                || "sp_data_eo_fetch".equalsIgnoreCase(procedureName);
    }

    private static void enrichRwsOfficerFields(Connection conn, JSONArray columns, JSONArray rows)
            throws Exception {
        int ticketIndex = -1;
        for (int index = 0; index < columns.length(); index++) {
            String label = columns.optString(index, "");
            if ("Ticket ID".equalsIgnoreCase(label) || "pdo_ticket_id".equalsIgnoreCase(label)) {
                ticketIndex = index;
                break;
            }
        }
        if (ticketIndex < 0) return;

        int engineerNameIndex = ensureColumn(columns, "RWS Engineer Name");
        int engineerDesignationIndex = ensureColumn(columns, "RWS Engineer Designation");
        int aeeNameIndex = ensureColumn(columns, "RWS AEE Name");
        int eeNameIndex = ensureColumn(columns, "RWS EE Name");
        String sql = "SELECT v.rws_engineer_name, v.rws_engineer_designation, "
                + "v.rws_aee_name, v.rws_ee_name "
                + "FROM pdo_crm_data c LEFT JOIN pdo_village_data_new v "
                + "ON v.pdo_taluka = c.pdo_taluka "
                + "AND v.pdo_gram_panchayat = c.pdo_gram_panchayat "
                + "AND v.pdo_enabled = '1' "
                + "WHERE c.pdo_ticket_id = ? LIMIT 1";
        try (PreparedStatement lookup = conn.prepareStatement(sql)) {
            for (int index = 0; index < rows.length(); index++) {
                JSONArray row = rows.optJSONArray(index);
                if (row == null || ticketIndex >= row.length()) continue;
                lookup.setString(1, row.optString(ticketIndex, ""));
                try (ResultSet result = lookup.executeQuery()) {
                    if (result.next()) {
                        row.put(engineerNameIndex, result.getString("rws_engineer_name") == null
                                ? "" : result.getString("rws_engineer_name"));
                        row.put(engineerDesignationIndex, result.getString("rws_engineer_designation") == null
                                ? "" : result.getString("rws_engineer_designation"));
                        row.put(aeeNameIndex, result.getString("rws_aee_name") == null
                                ? "" : result.getString("rws_aee_name"));
                        row.put(eeNameIndex, result.getString("rws_ee_name") == null
                                ? "" : result.getString("rws_ee_name"));
                    }
                }
            }
        }
    }

    private static int ensureColumn(JSONArray columns, String name) {
        for (int index = 0; index < columns.length(); index++) {
            if (name.equalsIgnoreCase(columns.optString(index, ""))) return index;
        }
        columns.put(name);
        return columns.length() - 1;
    }

    private static int categoryIndex(JSONArray columns) {
        for (int index = 0; index < columns.length(); index++) {
            String label = columns.optString(index, "");
            if ("Issue Category".equalsIgnoreCase(label)
                    || "issue_category".equalsIgnoreCase(label)
                    || "Category".equalsIgnoreCase(label)
                    || "Complaint Category".equalsIgnoreCase(label)
                    || "pdo_issue_category".equalsIgnoreCase(label)) {
                return index;
            }
        }
        return -1;
    }

    private static JSONArray scopedRows(String role, JSONArray rows, int categoryIndex) {
        JSONArray filtered = new JSONArray();
        if (categoryIndex < 0) {
            Config.log("Category restriction failed closed because result has no category column");
            return filtered;
        }
        for (int index = 0; index < rows.length(); index++) {
            JSONArray row = rows.optJSONArray(index);
            if (row == null || categoryIndex >= row.length()) continue;
            String category = row.optString(categoryIndex, "");
            if (MobileComplaintWorkflow.canViewScopedCategory(role, category)) {
                filtered.put(row);
            }
        }
        return filtered;
    }

    private static int identityParameterIndex(String procedureName) {
        switch (procedureName.toLowerCase(java.util.Locale.ROOT)) {
            case "sp_data_pdo_rtm":
            case "sp_data_eo_rtm":
            case "sp_data_ceo_rtm": return 5;
            default: return -1;
        }
    }

    @Override
    public void destroy() {
        Config.closeConnection();
    }

    @Override
    protected void doOptions(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        setAccessControlHeaders(resp);
    }

    private void setAccessControlHeaders(HttpServletResponse resp) {
        resp.setHeader("Access-Control-Allow-Origin", "*");
        resp.setHeader("Access-Control-Allow-Methods", "*");
        resp.setHeader("Access-Control-Allow-Headers", "*");
    }

    protected void processRequest(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        setAccessControlHeaders(response);
        request.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");

        PrintWriter out = null;
        try {
            String ipAddress = request.getHeader("X-FORWARDED-FOR");
            if (ipAddress == null) {
                ipAddress = request.getRemoteAddr();
            }

            out = response.getWriter();
            JSONObject json = new JSONObject();

            try {
                StringBuilder sb = new StringBuilder();
                BufferedReader reader = request.getReader();

                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }

                String requestBody = sb.toString();
                reader.close();

                Config.log("Incoming body from " + ipAddress + ": " + requestBody);

                JSONObject requestJSON = new JSONObject(requestBody);
                JSONObject result = getDynamicProcedureData(request, requestJSON);

                out.print(result.toString());
            } catch (Exception ex) {
                json.put("success", false);
                json.put("result", "Request Invalid!");
                out.print(json.toString());
            }
        } catch (IOException ioEx) {
            Config.log(" <== END Response Writer Error:" + ioEx.getMessage());
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        processRequest(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        processRequest(request, response);
    }

    @Override
    public String getServletInfo() {
        return "API servlet with dynamic stored procedure execution (UTF-8 safe)";
    }
}
