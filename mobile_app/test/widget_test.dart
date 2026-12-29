import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pdo_crm_mobile/app_config.dart';
import 'package:pdo_crm_mobile/main.dart';
import 'package:pdo_crm_mobile/screens/officer_login_screen.dart';

void main() {
  test('CRM pages open directly without adding a username parameter', () {
    final portalUris = [
      AppConfig.citizenPortalUri,
      AppConfig.ceoDashboardUri,
      AppConfig.eoDashboardUri,
      AppConfig.pdoDashboardUri,
    ];
    expect(portalUris, everyElement(isNotNull));
    for (final uri in portalUris) {
      expect(uri!.queryParameters.containsKey('username'), isFalse);
    }

    expect(AppConfig.ceoDashboardUri?.path, '/pdomobile/ceodashboard.html');
    expect(AppConfig.eoDashboardUri?.path, '/pdomobile/eodashboard.html');
    expect(AppConfig.pdoDashboardUri?.path, '/pdomobile/pdodashboard.html');
  });

  testWidgets('shows citizen and officer entry points', (tester) async {
    tester.view.physicalSize = const Size(800, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(const PdoCrmApp());

    expect(find.text('Gramaphone Chitradurga'), findsOneWidget);
    expect(find.text('I am a citizen'), findsOneWidget);
    expect(find.text('I am officer/employee'), findsOneWidget);

    await tester.tap(find.text('ಕನ್ನಡ'));
    await tester.pump();
    expect(find.text('ಗ್ರಾಮಫೋನ್ ಚಿತ್ರದುರ್ಗ'), findsOneWidget);
    expect(find.text('Gramaphone Chitradurga'), findsNothing);

    await tester.tap(find.text('English'));
    await tester.pump();
    expect(find.text('Gramaphone Chitradurga'), findsOneWidget);
    expect(find.text('ಗ್ರಾಮಫೋನ್ ಚಿತ್ರದುರ್ಗ'), findsNothing);
  });

  testWidgets('officer forgot-password link uses the selected language', (
    tester,
  ) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: OfficerLoginScreen(kannada: true, restoreSession: false),
      ),
    );

    final kannadaLink = find.widgetWithText(TextButton, 'ಪಾಸ್‌ವರ್ಡ್ ಮರೆತಿದ್ದೀರಾ?');
    expect(kannadaLink, findsOneWidget);
    expect(tester.widget<TextButton>(kannadaLink).onPressed, isNotNull);
    expect(find.text('Forgot password?'), findsNothing);

    await tester.pumpWidget(
      const MaterialApp(home: OfficerLoginScreen(restoreSession: false)),
    );
    expect(find.widgetWithText(TextButton, 'Forgot password?'), findsOneWidget);
    expect(kannadaLink, findsNothing);
  });

  testWidgets('officer role dropdown exposes separate RWS roles', (
    tester,
  ) async {
    await tester.pumpWidget(
      const MaterialApp(home: OfficerLoginScreen(restoreSession: false)),
    );
    await tester.pumpAndSettle();

    expect(find.byType(DropdownButtonFormField<String>), findsOneWidget);
    await tester.tap(find.byType(DropdownButtonFormField<String>));
    await tester.pumpAndSettle();

    expect(find.text('AE'), findsWidgets);
    expect(find.text('JE'), findsWidgets);
    expect(find.text('AEE'), findsWidgets);
    expect(find.text('EE'), findsWidgets);
  });
}
