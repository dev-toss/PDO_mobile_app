import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pdo_crm_mobile/app_config.dart';
import 'package:pdo_crm_mobile/main.dart';

void main() {
  test('CRM pages open directly without adding a username parameter', () {
    final portalUris = [
      AppConfig.citizenPortalUri,
      AppConfig.agentUri,
      AppConfig.agentDashboardUri,
      AppConfig.nodalDashboardUri,
      AppConfig.ceoDashboardUri,
      AppConfig.eoDashboardUri,
      AppConfig.pdoDashboardUri,
      AppConfig.userMasterUri,
      AppConfig.slaMasterUri,
    ];
    expect(portalUris, everyElement(isNotNull));
    for (final uri in portalUris) {
      expect(uri!.queryParameters.containsKey('username'), isFalse);
    }

    expect(AppConfig.agentUri?.path, '/pdocrm/agent.html');
    expect(AppConfig.agentDashboardUri?.path, '/pdocrm/agentdashboard.html');
    expect(AppConfig.nodalDashboardUri?.path, '/pdocrm/index.html');
    expect(AppConfig.ceoDashboardUri?.path, '/pdocrm/ceodashboard.html');
    expect(AppConfig.eoDashboardUri?.path, '/pdocrm/eodashboard.html');
    expect(AppConfig.pdoDashboardUri?.path, '/pdocrm/pdodashboard.html');
    expect(AppConfig.userMasterUri?.path, '/pdocrm/villagemaster.html');
    expect(AppConfig.slaMasterUri?.path, '/pdocrm/slamaster.html');
  });

  testWidgets('shows citizen and agent entry points', (tester) async {
    tester.view.physicalSize = const Size(800, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(const PdoCrmApp());

    expect(find.text('PDO CRM'), findsOneWidget);
    expect(find.text('I am a citizen'), findsOneWidget);
    await tester.tap(find.text('I am an officer'));
    await tester.pumpAndSettle();
    expect(find.text('Open agent portal'), findsOneWidget);
    expect(find.text('Open agent dashboard'), findsOneWidget);
    expect(find.text('Open Nodal Officer dashboard'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Open CEO dashboard'),
      400,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Open CEO dashboard'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Open EO dashboard'),
      400,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Open EO dashboard'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Open PDO dashboard'),
      400,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Open PDO dashboard'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Open User Master'),
      400,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Open User Master'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Open SLA Master'),
      400,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Open SLA Master'), findsOneWidget);
  });
}
