abstract final class AppConfig {
  static const _portalBase = 'https://vbot.samparkccs.in:8553/pdomobile';

  static const citizenPortalWebUrl = String.fromEnvironment(
    'CITIZEN_PORTAL_WEB_URL',
    defaultValue: '$_portalBase/citizen.html',
  );
  static const officerAuthWebUrl = String.fromEnvironment(
    'OFFICER_AUTH_URL',
    defaultValue: '$_portalBase/officer-auth',
  );
  static const ceoDashboardWebUrl = String.fromEnvironment(
    'CEO_DASHBOARD_WEB_URL',
    defaultValue: '$_portalBase/ceodashboard.html',
  );
  static const eoDashboardWebUrl = String.fromEnvironment(
    'EO_DASHBOARD_WEB_URL',
    defaultValue: '$_portalBase/eodashboard.html',
  );
  static const pdoDashboardWebUrl = String.fromEnvironment(
    'PDO_DASHBOARD_WEB_URL',
    defaultValue: '$_portalBase/pdodashboard.html',
  );

  static Uri? get citizenPortalUri => _webUri(citizenPortalWebUrl);
  static Uri? get officerAuthUri => _webUri(officerAuthWebUrl);

  static Uri? get ceoDashboardUri => _webUri(ceoDashboardWebUrl);

  static Uri? get eoDashboardUri => _webUri(eoDashboardWebUrl);

  static Uri? get pdoDashboardUri => _webUri(pdoDashboardWebUrl);

  static Uri? officerDashboardUri(String role) => switch (role) {
    'PDO' || 'AE' || 'JE' => pdoDashboardUri,
    'EO' || 'AEE' || 'AD-NREGA' || 'AD-PR' => eoDashboardUri,
    'CEO' || 'EE' || 'DS' || 'PD' || 'CPO' => ceoDashboardUri,
    _ => null,
  };

  static Uri? _webUri(String url) {
    final uri = Uri.tryParse(url);
    if (uri == null || uri.host.isEmpty || uri.scheme != 'https') {
      return null;
    }
    return uri;
  }
}
