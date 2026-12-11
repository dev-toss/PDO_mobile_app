import 'package:flutter/material.dart';

import 'app_config.dart';
import 'screens/portal_screen.dart';
import 'screens/home_screen.dart';

void main() {
  runApp(const PdoCrmApp());
}

const _background = Color(0xFFFAF6EB);
const _surface = Color(0xFFFFFFFF);
const _ink = Color(0xFF301737);
const _muted = Color(0xFF665866);
const _primary = Color(0xFF431447);
const _accent = Color(0xFFFFB91B);
const _line = Color(0xFFE2D7C6);
const _soft = Color(0xFFF4EAD6);
const _error = Color(0xFFB3261E);

class PdoCrmApp extends StatelessWidget {
  const PdoCrmApp({super.key});

  ThemeData _theme({required bool dark}) {
    final primary = dark ? const Color(0xFFE5B4E9) : _primary;
    final onPrimary = dark ? const Color(0xFF301033) : Colors.white;
    final background = dark ? const Color(0xFF19131A) : _background;
    final surface = dark ? const Color(0xFF251D26) : _surface;
    final foreground = dark ? const Color(0xFFF6EDF4) : _ink;
    final muted = dark ? const Color(0xFFCEBDCB) : _muted;
    final border = dark ? const Color(0xFF665369) : _line;
    final soft = dark ? const Color(0xFF392B3B) : _soft;
    final error = dark ? const Color(0xFFF19B94) : _error;
    final scheme =
        ColorScheme.fromSeed(
          seedColor: primary,
          brightness: dark ? Brightness.dark : Brightness.light,
        ).copyWith(
          primary: primary,
          onPrimary: onPrimary,
          secondary: _accent,
          tertiary: dark ? const Color(0xFFB5D191) : const Color(0xFF507333),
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
      title: 'Gramaphone Chitradurga',
      theme: _theme(dark: false),
      darkTheme: _theme(dark: true),
      themeMode: ThemeMode.system,
      home: const HomeScreen(),
      routes: {
        '/citizen': (_) => PortalScreen(
          uri: AppConfig.citizenPortalUri,
        ),
      },
    );
  }
}
