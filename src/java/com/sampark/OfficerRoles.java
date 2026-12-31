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
    public static final int AD_NREGA_CODE = 43;
    public static final int AD_PR_CODE = 44;
    public static final int DS_CODE = 45;
    public static final int PD_CODE = 46;
    public static final int CPO_CODE = 47;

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
            case "AD-NREGA": return AD_NREGA_CODE;
            case "AD-PR": return AD_PR_CODE;
            case "DS": return DS_CODE;
            case "PD": return PD_CODE;
            case "CPO": return CPO_CODE;
            default: return 0;
        }
    }

    public static boolean isNonWaterMonitor(String role) {
        int code = code(role);
        return code == DS_CODE || code == PD_CODE || code == CPO_CODE;
    }

    public static boolean isMonitor(String role) {
        return code(role) == EE_CODE || isNonWaterMonitor(role);
    }

    public static String dashboardPath(String role) {
        if (isMonitor(role)) return "ceodashboard.html";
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
            case "AD-NREGA":
            case "AD-PR":
                return "eodashboard.html";
            case "CEO":
                return "ceodashboard.html";
            default:
                throw new IllegalArgumentException("Unknown officer role");
        }
    }

    public static boolean canOpenDashboard(String role, String dashboardPath) {
        if (role == null || dashboardPath == null) {
            return false;
        }
        return code(role) != 0 && dashboardPath.equals("/" + dashboardPath(role));
    }
}
