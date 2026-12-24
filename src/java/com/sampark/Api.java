package com.sampark;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.json.JSONArray;
import org.json.JSONObject;

public class Api extends HttpServlet {

    private static final long serialVersionUID = 1L;

    public JSONObject getDynamicProcedureData(HttpServletRequest request, JSONObject recvRequest) {
        JSONObject json = new JSONObject();
        JSONArray list = new JSONArray();
        Connection conn = null;

        try {
            JSONArray params = recvRequest.getJSONArray("procedure_param");
            String procedureName = recvRequest.getString("procedure_name");
            String role = OfficerAuthServlet.sessionRole(request);
            if (role != null && !OfficerAuthFilter.procedureAllowed(role, procedureName)) {
                return new JSONObject().put("success", false).put("result", "Not authorized for this operation");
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
            conn = Config.getConnection(); 
            PreparedStatement stmt = conn.prepareCall(sql);

            for (int index = 0; index < params.length(); ++index) {
                stmt.setString(index + 1, params.getString(index));
            }

            Config.log("Executing: " + stmt.toString());

            ResultSet rs = stmt.executeQuery();
            ResultSetMetaData rsmd = rs.getMetaData();
            JSONArray colArray = new JSONArray();

            for (int i = 1; i <= rsmd.getColumnCount(); ++i) {
                colArray.put(rsmd.getColumnLabel(i));
            }

            while (rs.next()) {
                JSONArray colDataArray = new JSONArray();
                for (int i = 1; i <= rsmd.getColumnCount(); ++i) {
                    String colData = rs.getString(i);
                    colDataArray.put(colData == null ? "" : colData);
                }
                list.put(colDataArray);
            }

            rs.close();
            stmt.close();

            if ("sp_data_eo_rtm".equalsIgnoreCase(procedureName)
                    || "sp_data_ceo_rtm".equalsIgnoreCase(procedureName)) {
                DashboardOverdue.includeUpstream(conn, colArray, list,
                        "sp_data_ceo_rtm".equalsIgnoreCase(procedureName));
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
