import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'officer_login_screen.dart';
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
                              onPressed: () => Navigator.of(context).push(
                                MaterialPageRoute<void>(
                                  builder: (_) => PortalScreen(
                                    uri: AppConfig.citizenPortalUri?.replace(
                                      queryParameters: {
                                        ...?AppConfig
                                            .citizenPortalUri
                                            ?.queryParameters,
                                        'lang': kannada ? 'kn' : 'en',
                                      },
                                    ),
                                  ),
                                ),
                              ),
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
                                  builder: (_) =>
                                      OfficerLoginScreen(kannada: kannada),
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
