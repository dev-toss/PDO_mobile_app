import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../app_config.dart';
import 'portal_screen.dart';

const _officerChannel = MethodChannel('pdo.crm/file_picker');
const _roles = ['PDO', 'EO', 'CEO', 'AE', 'JE', 'AEE', 'EE'];
const _roleLabels = <String, String>{
  'PDO': 'PDO',
  'EO': 'EO',
  'CEO': 'CEO',
  'AE': 'AE',
  'JE': 'JE',
  'AEE': 'AEE',
  'EE': 'EE',
};

class OfficerLoginScreen extends StatefulWidget {
  const OfficerLoginScreen({
    super.key,
    this.kannada = false,
    this.restoreSession = true,
  });
  final bool kannada;
  final bool restoreSession;

  @override
  State<OfficerLoginScreen> createState() => _OfficerLoginScreenState();
}

class _OfficerLoginScreenState extends State<OfficerLoginScreen> {
  final _username = TextEditingController();
  final _password = TextEditingController();
  String _role = 'PDO';
  String? _error;
  bool _busy = true;
  bool _showPassword = false;
  bool _openingDashboard = false;
  String tr(String english, String kannada) =>
      widget.kannada ? kannada : english;

  @override
  void initState() {
    super.initState();
    if (widget.restoreSession) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _restoreSession());
    } else {
      _busy = false;
    }
  }

  @override
  void dispose() {
    _username.dispose();
    _password.dispose();
    super.dispose();
  }

  Future<Map<String, dynamic>?> _request(
    String method, {
    Map<String, String>? body,
  }) async {
    final endpoint = AppConfig.officerAuthUri;
    if (endpoint == null) {
      throw const FormatException('Invalid officer sign-in URL.');
    }
    final response = await _officerChannel.invokeMethod<String>(method, {
      'endpoint': endpoint.toString(),
      ...?body,
    });
    if (response == null) return null;
    return jsonDecode(response) as Map<String, dynamic>;
  }

  Future<void> _restoreSession() async {
    try {
      final session = await _request('officerSession');
      if (session?['authenticated'] == true) {
        await _openDashboard(session!['role'] as String);
        return;
      }
    } catch (_) {
      // No saved officer session; show the login form.
    }
    if (mounted) setState(() => _busy = false);
  }

  Uri? _dashboardUri(String role) => switch (role) {
    'PDO' => AppConfig.pdoDashboardUri,
    'EO' => AppConfig.eoDashboardUri,
    'CEO' => AppConfig.ceoDashboardUri,
    'AE' || 'JE' => AppConfig.pdoDashboardUri,
    'AEE' => AppConfig.eoDashboardUri,
    'EE' => AppConfig.ceoDashboardUri,
    _ => null,
  };

  Future<void> _openDashboard(String role) async {
    if (!mounted || _openingDashboard) return;
    final uri = _dashboardUri(role);
    if (uri == null) {
      setState(() {
        _busy = false;
        _error = 'No dashboard is configured for this role.';
      });
      return;
    }
    _openingDashboard = true;
    Navigator.of(context).pushReplacement(
      MaterialPageRoute<void>(
        builder: (_) => PortalScreen(
          uri: uri,
          kannada: widget.kannada,
          officerDashboard: true,
        ),
      ),
    );
  }

  Future<void> _signIn() async {
    FocusScope.of(context).unfocus();
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final result = await _request(
        'officerLogin',
        body: {
          'username': _username.text.trim(),
          'password': _password.text,
          'role': _role,
        },
      );
      if (result?['success'] == true) {
        await _openDashboard(result!['role'] as String);
      } else if (mounted) {
        setState(() {
          _error = result?['message'] as String? ?? 'Sign-in failed.';
          _busy = false;
        });
      }
    } on PlatformException catch (error) {
      if (mounted) {
        setState(() {
          _error = error.message ?? 'Could not connect to the sign-in service.';
          _busy = false;
        });
      }
    } catch (_) {
      if (mounted) {
        setState(() {
          _error = 'Could not sign in. Check the connection and try again.';
          _busy = false;
        });
      }
    }
  }

  Future<void> _forgotPassword() async {
    final mobile = _username.text.trim();
    if (!RegExp(r'^\d{10}$').hasMatch(mobile)) {
      setState(() => _error = 'Enter your 10-digit mobile number first.');
      return;
    }
    try {
      final result = await _request(
        'officerForgotPassword',
        body: {'username': mobile},
      );
      if (mounted) {
        setState(
          () => _error = result?['message'] as String? ?? 'Request submitted.',
        );
      }
    } catch (_) {
      if (mounted) {
        setState(() => _error = 'Could not submit the reset request.');
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    return Scaffold(
      appBar: AppBar(
        leading: IconButton(
          tooltip: tr('Back', 'ಹಿಂದೆ'),
          icon: const Icon(Icons.arrow_back),
          onPressed: () => Navigator.of(context).maybePop(),
        ),
        title: Text(tr('Officer sign in', 'ಅಧಿಕಾರಿ ಪ್ರವೇಶ')),
        actions: [
          IconButton(
            tooltip: tr('Home', 'ಮುಖಪುಟ'),
            icon: const Icon(Icons.home_outlined),
            onPressed: () =>
                Navigator.of(context).popUntil((route) => route.isFirst),
          ),
        ],
      ),
      body: _busy
          ? const Center(child: CircularProgressIndicator())
          : SafeArea(
              child: Center(
                child: SingleChildScrollView(
                  padding: const EdgeInsets.all(20),
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 440),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Text(
                          tr(
                            'Choose your dashboard',
                            'ನಿಮ್ಮ ಡ್ಯಾಶ್‌ಬೋರ್ಡ್ ಆಯ್ಕೆಮಾಡಿ',
                          ),
                          style: theme.textTheme.titleMedium,
                        ),
                        const SizedBox(height: 12),
                        DropdownButtonFormField<String>(
                          initialValue: _role,
                          decoration: InputDecoration(
                            labelText: tr('Role', 'Role'),
                          ),
                          items: [
                            for (final role in _roles)
                              DropdownMenuItem<String>(
                                value: role,
                                child: Text(_roleLabels[role]!),
                              ),
                          ],
                          onChanged: _busy
                              ? null
                              : (value) {
                                  if (value == null) return;
                                  setState(() {
                                    _role = value;
                                    _error = null;
                                  });
                                },
                        ),
                        const SizedBox(height: 12),
                        TextField(
                          controller: _username,
                          keyboardType: TextInputType.phone,
                          textInputAction: TextInputAction.next,
                          autofillHints: const [AutofillHints.username],
                          decoration: InputDecoration(
                            labelText: tr(
                              'Mobile number / User ID',
                              'ಮೊಬೈಲ್ ಸಂಖ್ಯೆ / ಬಳಕೆದಾರ ಐಡಿ',
                            ),
                          ),
                        ),
                        const SizedBox(height: 12),
                        TextField(
                          controller: _password,
                          obscureText: !_showPassword,
                          textInputAction: TextInputAction.done,
                          autofillHints: const [AutofillHints.password],
                          onSubmitted: (_) => _signIn(),
                          decoration: InputDecoration(
                            labelText: tr('Password', 'ಪಾಸ್‌ವರ್ಡ್'),
                            suffixIcon: IconButton(
                              onPressed: () => setState(
                                () => _showPassword = !_showPassword,
                              ),
                              icon: Icon(
                                _showPassword
                                    ? Icons.visibility_off
                                    : Icons.visibility,
                              ),
                            ),
                          ),
                        ),
                        if (_error != null) ...[
                          const SizedBox(height: 12),
                          Text(
                            widget.kannada
                                ? 'ಪ್ರವೇಶ ವಿಫಲವಾಗಿದೆ. ನಿಮ್ಮ ವಿವರಗಳು, ಆಯ್ಕೆಮಾಡಿದ ಪಾತ್ರ ಮತ್ತು ಸಂಪರ್ಕವನ್ನು ಪರಿಶೀಲಿಸಿ.'
                                : _error!,
                            style: TextStyle(color: colors.error),
                          ),
                        ],
                        const SizedBox(height: 20),
                        FilledButton(
                          onPressed: _signIn,
                          child: Text(tr('Sign in', 'ಪ್ರವೇಶಿಸಿ')),
                        ),
                        TextButton(
                          onPressed: _forgotPassword,
                          child: Text(
                            tr(
                              'Forgot password?',
                              'à²ªà²¾à²¸à³à²µà²°à³à²¡à³ à²®à²°à³†à²¤à²¿à²¦à³à²¦à³€à²°à²¾?',
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
    );
  }
}
