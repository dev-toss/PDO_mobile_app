package com.sampark;

/** Central role codes and dashboard compatibility rules for officer accounts. */
public final class OfficerRoles {
    public static final int PDO_CODE = 36;
    public static final int EO_CODE = 37;
    public static final int CEO_CODE = 38;
    public static final int AE_CODE = 39;
    public static final int JE_CODE = 40;
    public static final int AEE_CODE = 41;
    public static final int EE_CODE = 42;

    private OfficerRoles() {
    }

    public static int code(String role) {
        if (role == null) {
            return 0;
        }
        switch (role.trim().toUpperCase()) {
            case "PDO": return PDO_CODE;
            case "EO": return EO_CODE;
            case "CEO": return CEO_CODE;
            case "AE": return AE_CODE;
            case "JE": return JE_CODE;
            case "AEE": return AEE_CODE;
            case "EE": return EE_CODE;
            default: return 0;
        }
    }

    public static String dashboardPath(String role) {
        if (role == null) {
            throw new IllegalArgumentException("Unknown officer role");
        }
        switch (role.trim().toUpperCase()) {
            case "PDO":
            case "AE":
            case "JE":
                return "pdodashboard.html";
            case "EO":
            case "AEE":
                return "eodashboard.html";
            case "CEO":
            case "EE":
                return "ceodashboard.html";
            default:
                throw new IllegalArgumentException("Unknown officer role");
        }
    }

    public static boolean canOpenDashboard(String role, String dashboardPath) {
        if (role == null || dashboardPath == null) {
            return false;
        }
        String normalized = role.trim().toUpperCase();
        switch (dashboardPath) {
            case "/pdodashboard.html":
                return "PDO".equals(normalized) || "AE".equals(normalized) || "JE".equals(normalized);
            case "/eodashboard.html":
                return "EO".equals(normalized) || "AEE".equals(normalized);
            case "/ceodashboard.html":
                return "CEO".equals(normalized) || "EE".equals(normalized);
            default:
                return false;
        }
    }
}
