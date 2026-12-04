import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:webview_flutter/webview_flutter.dart';

import '../app_config.dart';

class AgentPortalScreen extends StatefulWidget {
  const AgentPortalScreen({super.key, this.uri});

  final Uri? uri;

  @override
  State<AgentPortalScreen> createState() => _AgentPortalScreenState();
}

class _AgentPortalScreenState extends State<AgentPortalScreen> {
  late final WebViewController _controller;
  late final Uri? _uri;
  bool _isLoading = true;
  String? _errorMessage;

  @override
  void initState() {
    super.initState();
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
    _uri = widget.uri ?? AppConfig.agentUri;
    final uri = _uri;
    if (uri != null) {
      _controller = WebViewController();
      _configureAndLoad(uri);
    }
  }

  @override
  void dispose() {
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    super.dispose();
  }

  Future<void> _configureAndLoad(Uri uri) async {
    try {
      await _controller.setJavaScriptMode(JavaScriptMode.unrestricted);
      await _controller.setNavigationDelegate(
        NavigationDelegate(
          onPageStarted: (_) {
            if (mounted) {
              setState(() {
                _isLoading = true;
                _errorMessage = null;
              });
            }
          },
          onPageFinished: (_) {
            if (mounted) {
              setState(() => _isLoading = false);
            }
          },
          onWebResourceError: (error) {
            if (error.isForMainFrame == true && mounted) {
              setState(() {
                _isLoading = false;
                _errorMessage = error.description;
              });
            }
          },
          onNavigationRequest: (request) {
            final destination = Uri.tryParse(request.url);
            final isHttps = destination?.scheme == 'https';
            final isAgentOrigin =
                destination?.scheme == uri.scheme &&
                destination?.host == uri.host &&
                destination?.port == uri.port;
            return isHttps || isAgentOrigin
                ? NavigationDecision.navigate
                : NavigationDecision.prevent;
          },
        ),
      );
      await _controller.loadRequest(uri);
    } catch (error) {
      if (mounted) {
        setState(() {
          _isLoading = false;
          _errorMessage = 'Could not load the agent page: $error';
        });
      }
    }
  }

  Future<void> _retry() async {
    final uri = _uri;
    if (uri == null) return;

    setState(() {
      _isLoading = true;
      _errorMessage = null;
    });
    try {
      await _controller.loadRequest(uri);
    } catch (error) {
      if (mounted) {
        setState(() {
          _isLoading = false;
          _errorMessage = 'Could not load the agent page: $error';
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final uri = _uri;
    return Scaffold(
      body: uri == null
          ? const _PortalMessage(
              icon: Icons.link_off,
              title: 'Agent URL is invalid',
              message:
                  'Set AGENT_WEB_URL to an HTTPS address or the configured '
                  'agent server address, then restart the app.',
            )
          : _errorMessage != null
          ? _PortalMessage(
              icon: Icons.cloud_off,
              title: 'Unable to open agent page',
              message: _errorMessage!,
              onRetry: _retry,
            )
          : Stack(
              children: [
                WebViewWidget(controller: _controller),
                if (_isLoading)
                  const Align(
                    alignment: Alignment.topCenter,
                    child: LinearProgressIndicator(),
                  ),
                Positioned(
                  top: 8,
                  right: 8,
                  child: Material(
                    color: Theme.of(context).colorScheme.surface.withValues(
                      alpha: 0.8,
                    ),
                    shape: const CircleBorder(),
                    child: IconButton(
                      onPressed: _retry,
                      tooltip: 'Reload agent page',
                      icon: const Icon(Icons.refresh),
                    ),
                  ),
                ),
              ],
            ),
    );
  }
}

class _PortalMessage extends StatelessWidget {
  const _PortalMessage({
    required this.icon,
    required this.title,
    required this.message,
    this.onRetry,
  });

  final IconData icon;
  final String title;
  final String message;
  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icon, size: 48, color: Theme.of(context).colorScheme.primary),
            const SizedBox(height: 16),
            Text(title, style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 8),
            Text(message, textAlign: TextAlign.center),
            if (onRetry != null) ...[
              const SizedBox(height: 20),
              FilledButton(onPressed: onRetry, child: const Text('Try again')),
            ],
          ],
        ),
      ),
    );
  }
}
