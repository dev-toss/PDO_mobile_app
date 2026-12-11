import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pdo_crm_mobile/app_config.dart';
import 'package:pdo_crm_mobile/main.dart';

void main() {
  test('CRM pages open directly without adding a username parameter', () {
    final portalUris = [
      AppConfig.citizenPortalUri,
      AppConfig.nodalDashboardUri,
      AppConfig.ceoDashboardUri,
      AppConfig.eoDashboardUri,
      AppConfig.pdoDashboardUri,
    ];
    expect(portalUris, everyElement(isNotNull));
    for (final uri in portalUris) {
      expect(uri!.queryParameters.containsKey('username'), isFalse);
    }

    expect(AppConfig.nodalDashboardUri?.path, '/pdocrm/index.html');
    expect(AppConfig.ceoDashboardUri?.path, '/pdocrm/ceodashboard.html');
    expect(AppConfig.eoDashboardUri?.path, '/pdocrm/eodashboard.html');
    expect(AppConfig.pdoDashboardUri?.path, '/pdocrm/pdodashboard.html');
  });

  testWidgets('shows citizen and officer entry points', (tester) async {
    tester.view.physicalSize = const Size(800, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(const PdoCrmApp());

    expect(find.text('Gramaphone Chitradurga'), findsOneWidget);
    expect(find.text('I am a citizen'), findsOneWidget);
    await tester.tap(find.text('I am an officer'));
    await tester.pumpAndSettle();
    final buttons = find.descendant(
      of: find.byType(OutlinedButton),
      matching: find.byType(Text),
    );
    expect(tester.widgetList<Text>(buttons).map((label) => label.data), [
      'Open Nodal Officer dashboard',
      'Open PDO dashboard',
      'Open EO dashboard',
      'Open CEO dashboard',
    ]);
  });
}
