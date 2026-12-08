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
import javax.servlet.http.HttpSession;

import org.json.JSONArray;
import org.json.JSONObject;

public class Api extends HttpServlet {

    private static final long serialVersionUID = 1L;

    public JSONObject getDynamicProcedureData(JSONObject recvRequest) {
        JSONObject json = new JSONObject();
        JSONArray list = new JSONArray();
        Connection conn = null;

        try {
            JSONArray params = recvRequest.getJSONArray("procedure_param");

            StringBuilder paramBuilder = new StringBuilder();
            for (int index = 0; index < params.length(); ++index) {
                if (index > 0) {
                    paramBuilder.append(",");
                }
                paramBuilder.append("?");
            }
            String paramString = paramBuilder.toString();

            String sql = "call " + recvRequest.getString("procedure_name") + "(" + paramString + ")";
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
        HttpSession session = request.getSession(true);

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
                JSONObject result = getDynamicProcedureData(requestJSON);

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
