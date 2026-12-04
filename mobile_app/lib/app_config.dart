abstract final class AppConfig {
  static const agentWebUrl = String.fromEnvironment(
    'AGENT_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/agent.html',
  );
  static const agentDashboardWebUrl = String.fromEnvironment(
    'AGENT_DASHBOARD_WEB_URL',
    defaultValue: 'http://192.168.1.252:8080/pdocrm/agentdashboard.html',
  );
  static const agentId = String.fromEnvironment(
    'AGENT_ID',
    defaultValue: '9520669947',
  );

  static Uri? get agentUri => _agentUri(agentWebUrl);

  static Uri? get agentDashboardUri => _agentUri(agentDashboardWebUrl);

  static Uri? _agentUri(String url) {
    final uri = Uri.tryParse(url);
    if (uri == null ||
        uri.host.isEmpty ||
        (uri.scheme != 'https' &&
            !(uri.scheme == 'http' && uri.host == '192.168.1.252'))) {
      return null;
    }
    return uri.replace(
      queryParameters: {...uri.queryParameters, 'username': agentId},
    );
  }
}
