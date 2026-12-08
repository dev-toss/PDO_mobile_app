abstract final class AppConfig {
  static const citizenPortalWebUrl = String.fromEnvironment(
    'CITIZEN_PORTAL_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/citizen.html',
  );
  static const agentWebUrl = String.fromEnvironment(
    'AGENT_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/agent.html',
  );
  static const agentDashboardWebUrl = String.fromEnvironment(
    'AGENT_DASHBOARD_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/agentdashboard.html',
  );
  static const nodalDashboardWebUrl = String.fromEnvironment(
    'NODAL_DASHBOARD_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/index.html',
  );
  static const ceoDashboardWebUrl = String.fromEnvironment(
    'CEO_DASHBOARD_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/ceodashboard.html',
  );
  static const eoDashboardWebUrl = String.fromEnvironment(
    'EO_DASHBOARD_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/eodashboard.html',
  );
  static const pdoDashboardWebUrl = String.fromEnvironment(
    'PDO_DASHBOARD_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/pdodashboard.html',
  );
  static const userMasterWebUrl = String.fromEnvironment(
    'USER_MASTER_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/villagemaster.html',
  );
  static const slaMasterWebUrl = String.fromEnvironment(
    'SLA_MASTER_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/slamaster.html',
  );

  static Uri? get citizenPortalUri => _webUri(citizenPortalWebUrl);

  static Uri? get agentUri => _webUri(agentWebUrl);

  static Uri? get agentDashboardUri => _webUri(agentDashboardWebUrl);

  static Uri? get nodalDashboardUri => _webUri(nodalDashboardWebUrl);

  static Uri? get ceoDashboardUri => _webUri(ceoDashboardWebUrl);

  static Uri? get eoDashboardUri => _webUri(eoDashboardWebUrl);

  static Uri? get pdoDashboardUri => _webUri(pdoDashboardWebUrl);

  static Uri? get userMasterUri => _webUri(userMasterWebUrl);

  static Uri? get slaMasterUri => _webUri(slaMasterWebUrl);

  static Uri? _webUri(String url) {
    final uri = Uri.tryParse(url);
    if (uri == null ||
        uri.host.isEmpty ||
        (uri.scheme != 'https' &&
            !(uri.scheme == 'http' && uri.host == '192.168.1.252'))) {
      return null;
    }
    return uri;
  }
}
