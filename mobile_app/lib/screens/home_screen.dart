import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../app_config.dart';
import 'portal_screen.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  bool kannada = false;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final foreground = scheme.onPrimary;
    final shape = RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(10),
    );
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value:
          (ThemeData.estimateBrightnessForColor(scheme.primary) ==
                      Brightness.dark
                  ? SystemUiOverlayStyle.light
                  : SystemUiOverlayStyle.dark)
              .copyWith(statusBarColor: Colors.transparent),
      child: Scaffold(
        body: Container(
          width: double.infinity,
          decoration: BoxDecoration(
            gradient: LinearGradient(
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
              colors: [
                scheme.primary,
                Color.lerp(scheme.primary, foreground, 0.10)!,
              ],
            ),
          ),
          child: SafeArea(
            child: Column(
              children: [
                Align(
                  alignment: Alignment.topLeft,
                  child: Padding(
                    padding: const EdgeInsets.only(left: 12, top: 4),
                    child: TextButton.icon(
                      style: TextButton.styleFrom(foregroundColor: foreground),
                      onPressed: () => setState(() => kannada = !kannada),
                      icon: const Icon(Icons.translate),
                      label: Text(kannada ? 'English' : 'ಕನ್ನಡ'),
                    ),
                  ),
                ),
                Expanded(
                  child: Center(
                    child: SingleChildScrollView(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 14,
                        vertical: 16,
                      ),
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 420),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Center(
                              child: ClipRRect(
                                borderRadius: BorderRadius.circular(20),
                                child: Image.asset(
                                  'assets/gramaphone.jpeg',
                                  width: 112,
                                  height: 112,
                                  excludeFromSemantics: true,
                                ),
                              ),
                            ),
                            const SizedBox(height: 14),
                            Text(
                              'Gramaphone Chitradurga',
                              textAlign: TextAlign.center,
                              style: TextStyle(
                                color: foreground,
                                fontSize: 24,
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                            const SizedBox(height: 8),
                            Text(
                              kannada
                                  ? 'ಗ್ರಾಮದ ದೂರುಗಳನ್ನು ಸಲ್ಲಿಸಿ ಮತ್ತು ಪರಿಹರಿಸಿ'
                                  : 'Raise and resolve village complaints',
                              textAlign: TextAlign.center,
                              style: TextStyle(color: foreground, fontSize: 14),
                            ),
                            const SizedBox(height: 5),
                            Text(
                              kannada
                                  ? 'ಕರ್ನಾಟಕ ಪಂಚಾಯತ್ ರಾಜ್ · v3.0'
                                  : 'Karnataka Panchayat Raj · v3.0',
                              textAlign: TextAlign.center,
                              style: TextStyle(color: foreground, fontSize: 12),
                            ),
                            const SizedBox(height: 40),
                            FilledButton(
                              style: FilledButton.styleFrom(
                                backgroundColor: scheme.secondary,
                                foregroundColor: scheme.onSecondary,
                                shape: shape,
                                minimumSize: const Size(0, 48),
                              ),
                              onPressed: () =>
                                  Navigator.of(context).pushNamed('/citizen'),
                              child: Text(
                                kannada ? 'ನಾನು ನಾಗರಿಕ' : 'I am a citizen',
                              ),
                            ),
                            const SizedBox(height: 10),
                            OutlinedButton(
                              style: OutlinedButton.styleFrom(
                                foregroundColor: foreground,
                                shape: shape,
                                side: BorderSide(color: foreground),
                                minimumSize: const Size(0, 48),
                              ),
                              onPressed: () => Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => const _OfficerScreen(),
                                ),
                              ),
                              child: Text(
                                kannada ? 'ನಾನು ಅಧಿಕಾರಿ' : 'I am an officer',
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _OfficerScreen extends StatelessWidget {
  const _OfficerScreen();

  Widget _accessCard({
    required BuildContext context,
    required IconData icon,
    required String title,
    required String description,
    required String buttonText,
    required VoidCallback onPressed,
    Key? buttonKey,
    bool outlined = false,
  }) {
    final theme = Theme.of(context);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                CircleAvatar(
                  backgroundColor: theme.colorScheme.surfaceContainerHighest,
                  foregroundColor: theme.colorScheme.tertiary,
                  child: Icon(icon),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    title,
                    style: theme.textTheme.titleLarge?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            Text(description, style: theme.textTheme.bodyMedium),
            const SizedBox(height: 16),
            SizedBox(
              width: double.infinity,
              child: outlined
                  ? OutlinedButton.icon(
                      key: buttonKey,
                      onPressed: onPressed,
                      icon: const Icon(Icons.open_in_browser),
                      label: Text(buttonText),
                    )
                  : FilledButton.icon(
                      key: buttonKey,
                      onPressed: onPressed,
                      icon: const Icon(Icons.arrow_forward),
                      label: Text(buttonText),
                    ),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Officer portals'),
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(4),
          child: ColoredBox(
            color: Theme.of(context).colorScheme.secondary,
            child: const SizedBox(height: 4, width: double.infinity),
          ),
        ),
      ),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(20),
          children: [
            _accessCard(
              context: context,
              icon: Icons.account_balance_outlined,
              title: 'Nodal Officer dashboard',
              description: 'Open the Nodal Officer dashboard inside the app.',
              buttonText: 'Open Nodal Officer dashboard',
              outlined: true,
              onPressed: () {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => PortalScreen(
                      uri: AppConfig.nodalDashboardUri,
                    ),
                  ),
                );
              },
            ),
            const SizedBox(height: 12),
            _accessCard(
              context: context,
              icon: Icons.account_tree_outlined,
              title: 'PDO dashboard',
              description: 'Open the PDO dashboard inside the app.',
              buttonText: 'Open PDO dashboard',
              outlined: true,
              onPressed: () {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => PortalScreen(
                      uri: AppConfig.pdoDashboardUri,
                    ),
                  ),
                );
              },
            ),
            const SizedBox(height: 12),
            _accessCard(
              context: context,
              icon: Icons.account_balance_outlined,
              title: 'EO dashboard',
              description: 'Open the EO dashboard inside the app.',
              buttonText: 'Open EO dashboard',
              outlined: true,
              onPressed: () {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => PortalScreen(
                      uri: AppConfig.eoDashboardUri,
                    ),
                  ),
                );
              },
            ),
            const SizedBox(height: 12),
            _accessCard(
              context: context,
              icon: Icons.business_center_outlined,
              title: 'CEO dashboard',
              description: 'Open the CEO dashboard inside the app.',
              buttonText: 'Open CEO dashboard',
              outlined: true,
              onPressed: () {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => PortalScreen(
                      uri: AppConfig.ceoDashboardUri,
                    ),
                  ),
                );
              },
            ),
          ],
        ),
      ),
    );
  }
}
