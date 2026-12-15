package com.sampark;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

public class OfficerAuthFilter implements Filter {
    private static final Map<String, String> DASHBOARD_ROLES = new java.util.HashMap<String, String>();
    static {
        DASHBOARD_ROLES.put("/index.html", "NODAL");
        DASHBOARD_ROLES.put("/pdodashboard.html", "PDO");
        DASHBOARD_ROLES.put("/eodashboard.html", "EO");
        DASHBOARD_ROLES.put("/ceodashboard.html", "CEO");
    }

    @Override public void init(FilterConfig config) {}
    @Override public void destroy() {}

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest http = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        String path = http.getRequestURI().substring(http.getContextPath().length());
        String role = OfficerAuthServlet.sessionRole(http);
        String requiredRole = DASHBOARD_ROLES.get(path);

        if (requiredRole != null) {
            if (role != null && !requiredRole.equals(role)) {
                String target = OfficerAuthServlet.dashboardPath(role);
                resp.sendRedirect(http.getContextPath() + "/" + target);
                return;
            }
        }

        String requiredActionRole = actionRole(path);
        boolean officerResource = "/Api".equals(path) || "/FileDownload".equals(path)
                || requiredActionRole != null;
        if (officerResource && role != null
                && requiredActionRole != null && !requiredActionRole.equals(role)) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        http.setAttribute("officerRole", role);
        http.setAttribute("officerLoginId", OfficerAuthServlet.dashboardIdentity(http));
        chain.doFilter(http, response);
    }

    private static String actionRole(String path) {
        switch (path) {
            case "/nodal/status-update":
            case "/PdoStatusUpdateServlet": return "NODAL";
            case "/pdo/status-update": return "PDO";
            case "/eo/review-action": return "EO";
            case "/ceo/upload-action": return "CEO";
            default: return null;
        }
    }

    static boolean procedureAllowed(String role, String procedure) {
        if (role == null || procedure == null) return false;
        String name = procedure.toLowerCase(Locale.ROOT);
        if ("sp_fetchdropdowns".equals(name) || "sp_data_nodal_history".equals(name)) return true;
        switch (role) {
            case "NODAL":
                return set("sp_data_nodal_rtm", "sp_data_nodal_fetch",
                        "sp_data_nodal_assign_eo").contains(name);
            case "PDO":
                return set("sp_data_pdo_rtm", "sp_data_pdo_fetch").contains(name);
            case "EO":
                return set("sp_data_eo_rtm", "sp_data_eo_fetch").contains(name);
            case "CEO":
                return set("sp_data_ceo_rtm", "sp_data_ceo_fetch",
                        "sp_fetchdropdownscascade").contains(name);
            default:
                return false;
        }
    }

    private static Set<String> set(String... names) {
        return new HashSet<String>(Arrays.asList(names));
    }
}
