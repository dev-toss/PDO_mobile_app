import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pdo_crm_mobile/app_config.dart';
import 'package:pdo_crm_mobile/main.dart';

void main() {
  test('opens the agent page with the configured agent ID', () {
    expect(AppConfig.agentUri?.queryParameters['username'], '9520669947');
    expect(AppConfig.agentUri?.path, '/pdocrm/agent.html');
  });

  test('opens the agent dashboard with the configured agent ID', () {
    expect(
      AppConfig.agentDashboardUri?.queryParameters['username'],
      '9520669947',
    );
    expect(
      AppConfig.agentDashboardUri?.path,
      '/pdocrm/agentdashboard.html',
    );
  });

  test('opens the nodal dashboard with the configured agent ID', () {
    expect(
      AppConfig.nodalDashboardUri?.queryParameters['username'],
      '9520669947',
    );
    expect(
      AppConfig.nodalDashboardUri?.path,
      '/pdocrm/index.html',
    );
  });

  test('opens the CEO dashboard with the configured agent ID', () {
    expect(
      AppConfig.ceoDashboardUri?.queryParameters['username'],
      '9520669947',
    );
    expect(
      AppConfig.ceoDashboardUri?.path,
      '/pdocrm/ceodashboard.html',
    );
  });

  testWidgets('shows citizen and agent entry points', (tester) async {
    tester.view.physicalSize = const Size(800, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(const PdoCrmApp());

    expect(find.text('Karnataka PDO CRM'), findsOneWidget);
    expect(find.text('Start citizen demo'), findsOneWidget);
    expect(find.text('Open agent portal'), findsOneWidget);
    expect(find.text('Open agent dashboard'), findsOneWidget);
    expect(find.text('Open Nodal Officer dashboard'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Open CEO dashboard'),
      400,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Open CEO dashboard'), findsOneWidget);
  });

  testWidgets('completes a dummy citizen complaint flow', (tester) async {
    await tester.pumpWidget(const PdoCrmApp());

    await tester.tap(find.text('Start citizen demo'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('English'));
    await tester.pumpAndSettle();

    expect(find.text('Log in with your mobile number'), findsOneWidget);
    expect(find.byKey(const ValueKey('aadhaar-input')), findsNothing);
    final mobileInput = find.byKey(const ValueKey('mobile-input'));
    await tester.ensureVisible(mobileInput);
    await tester.tap(mobileInput);
    await tester.pump();
    tester.testTextInput.enterText('9876543210');
    await tester.pump();
    await tester.tap(find.text('Continue with mobile OTP'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const ValueKey('mobile-otp')), '123456');
    await tester.tap(find.text('Verify OTP'));
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('aadhaar-input')), findsOneWidget);
    await tester.enterText(
      find.byKey(const ValueKey('aadhaar-input')),
      '123456789012',
    );
    await tester.tap(find.byKey(const ValueKey('aadhaar-consent')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Send OTP'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const ValueKey('aadhaar-otp')), '123456');
    await tester.tap(find.text('Verify OTP'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('New complaint'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Road'));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('taluk-dropdown')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Channapatna').last);
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('gp-dropdown-Channapatna')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Hosahalli').last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Continue'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Continue'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Submit complaint'));
    await tester.pumpAndSettle();

    expect(find.text('GP-1045'), findsOneWidget);
    expect(find.text('Demo routing'), findsOneWidget);

    await tester.tap(find.text('My complaints'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Log out'));
    await tester.pumpAndSettle();

    final returningMobileInput = find.byKey(const ValueKey('mobile-input'));
    await tester.ensureVisible(returningMobileInput);
    await tester.tap(returningMobileInput);
    await tester.pump();
    tester.testTextInput.enterText('9876543210');
    await tester.pump();
    await tester.tap(find.text('Continue with mobile OTP'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const ValueKey('mobile-otp')), '123456');
    await tester.tap(find.text('Verify OTP'));
    await tester.pumpAndSettle();

    expect(find.text('Recent complaints'), findsOneWidget);
    expect(
      find.text(
        'Aadhaar was already verified for this number in this demo session.',
      ),
      findsOneWidget,
    );
    expect(find.byKey(const ValueKey('aadhaar-input')), findsNothing);
  });
}
