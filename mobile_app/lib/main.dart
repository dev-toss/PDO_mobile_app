import 'package:flutter/material.dart';

import 'app_config.dart';
import 'screens/agent_portal_screen.dart';
import 'screens/home_screen.dart';

void main() {
  runApp(const PdoCrmApp());
}

const _background = Color(0xFFE9EEEE);
const _surface = Color(0xFFFFFFFF);
const _ink = Color(0xFF14292F);
const _muted = Color(0xFF5D7076);
const _primary = Color(0xFF1F4E5F);
const _accent = Color(0xFFF2B705);
const _line = Color(0xFFD5DEDE);
const _soft = Color(0xFFE4EEF0);
const _error = Color(0xFFB3261E);

class PdoCrmApp extends StatelessWidget {
  const PdoCrmApp({super.key});

  ThemeData _theme({required bool dark}) {
    final primary = dark ? const Color(0xFF7CC3D6) : _primary;
    final onPrimary = dark ? const Color(0xFF06161B) : Colors.white;
    final background = dark ? const Color(0xFF0D1517) : _background;
    final surface = dark ? const Color(0xFF17242A) : _surface;
    final foreground = dark ? const Color(0xFFE6EEEF) : _ink;
    final muted = dark ? const Color(0xFF92A8AE) : _muted;
    final border = dark ? const Color(0xFF26373E) : _line;
    final soft = dark ? const Color(0xFF1E3038) : _soft;
    final error = dark ? const Color(0xFFF19B94) : _error;
    final scheme =
        ColorScheme.fromSeed(
          seedColor: primary,
          brightness: dark ? Brightness.dark : Brightness.light,
        ).copyWith(
          primary: primary,
          onPrimary: onPrimary,
          secondary: _accent,
          onSecondary: _ink,
          surface: surface,
          onSurface: foreground,
          surfaceContainerHighest: soft,
          outline: border,
          error: error,
          onError: dark ? const Color(0xFF2A0907) : Colors.white,
        );

    return ThemeData(
      colorScheme: scheme,
      useMaterial3: true,
      scaffoldBackgroundColor: background,
      textTheme: TextTheme(bodySmall: TextStyle(color: muted)),
      appBarTheme: AppBarTheme(
        backgroundColor: primary,
        foregroundColor: onPrimary,
        titleTextStyle: TextStyle(
          color: onPrimary,
          fontSize: 18,
          fontWeight: FontWeight.w700,
        ),
      ),
      cardTheme: CardThemeData(
        color: surface,
        elevation: 0,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(14),
          side: BorderSide(color: border),
        ),
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: surface,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: BorderSide(color: border, width: 2),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: BorderSide(color: border, width: 2),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: BorderSide(color: primary, width: 2),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Gram Complaint',
      theme: _theme(dark: false),
      darkTheme: _theme(dark: true),
      themeMode: ThemeMode.system,
      home: const HomeScreen(),
      routes: {
        '/citizen': (_) => AgentPortalScreen(
          uri: AppConfig.citizenPortalUri,
          useAgentUriWhenMissing: false,
        ),
      },
    );
  }
}
