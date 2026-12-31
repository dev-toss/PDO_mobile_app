package com.sampark;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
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
    private static final Set<String> DASHBOARDS = set("/pdodashboard.html", "/eodashboard.html", "/ceodashboard.html");

    @Override public void init(FilterConfig config) {}
    @Override public void destroy() {}

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest http = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        String path = http.getServletPath();
        String role = OfficerAuthServlet.sessionRole(http);
        if (role != null && DASHBOARDS.contains(path) && !OfficerRoles.canOpenDashboard(role, path)) {
            resp.sendRedirect(http.getContextPath() + "/" + OfficerAuthServlet.dashboardPath(role));
            return;
        }

        String requiredActionRole = actionRole(path);
        if (role != null && requiredActionRole != null && !actionAllowed(requiredActionRole, role)) {
            resp.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        http.setAttribute("officerRole", role);
        http.setAttribute("officerLoginId", OfficerAuthServlet.dashboardIdentity(http));
        chain.doFilter(http, response);
    }

    private static String actionRole(String path) {
        switch (path) {
            case "/statusupdate":
            case "/pdo/status-update": return "PDO";
            case "/EoReviewActionServlet":
            case "/eo/review-action": return "EO";
            case "/CeoUploadActionServlet":
            case "/ceo/upload-action": return "CEO";
            case "/adminpanel.html":
            case "/villagemaster.html":
            case "/slamaster.html":
            case "/officer-account-master":
            case "/village-master":
            case "/VillageMasterServlet":
            case "/sla-master":
            case "/SlaMasterServlet": return "ADMIN";
            default: return null;
        }
    }

    private static boolean actionAllowed(String action, String role) {
        if ("PDO".equals(action)) {
            return "PDO".equals(role) || "AE".equals(role) || "JE".equals(role);
        }
        if ("EO".equals(action)) {
            return "EO".equals(role) || "AEE".equals(role)
                    || "AD-NREGA".equals(role) || "AD-PR".equals(role);
        }
        return action.equals(role);
    }

    static boolean procedureAllowed(String role, String procedure) {
        if (role == null || procedure == null) return false;
        String name = procedure.toLowerCase(Locale.ROOT);
        if (OfficerRoles.isMonitor(role)) {
            return "sp_data_ceo_rtm".equals(name) || "sp_data_ceo_fetch".equals(name)
                    || "sp_ticket_history".equals(name) || "sp_fetchdropdowns".equals(name);
        }
        if ("sp_fetchdropdowns".equals(name) || "sp_ticket_history".equals(name)) return true;
        switch (role) {
            case "PDO":
            case "AE":
            case "JE":
                return set("sp_data_pdo_rtm", "sp_data_pdo_fetch").contains(name);
            case "EO":
            case "AEE":
            case "AD-NREGA":
            case "AD-PR":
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
