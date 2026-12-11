import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:webview_flutter/webview_flutter.dart';
import 'package:webview_flutter_android/webview_flutter_android.dart';


const _filePickerChannel = MethodChannel('pdo.crm/file_picker');

// Enhance the existing upload fields; the portal still submits its usual multipart form.
const _photoControls = r'''
(() => {
  for (const [id, kind, title] of [
    ['mBeforeImage', 'before', 'Take before photo / ಮೊದಲು ಫೋಟೋ ತೆಗೆಯಿರಿ'],
    ['mAfterImage', 'after', 'Take after photo / ನಂತರ ಫೋಟೋ ತೆಗೆಯಿರಿ']
  ]) {
    const field = document.getElementById(id);
    if (!field) continue;
    field.accept = 'application/x-gramaphone-' + kind;
    field.labels[0].textContent = title;
  }
  const audio = document.querySelector('#complaintForm input#attachments');
  if (!audio || document.getElementById('gram-photo-button')) return;
  audio.accept = 'audio/*';
  audio.labels[0].textContent = 'Voice attachment (optional) / ಧ್ವನಿ ಲಗತ್ತು';
  const button = document.createElement('button');
  button.type = 'button';
  button.id = 'gram-photo-button';
  button.textContent = 'Take complaint photo / ಫೋಟೋ ತೆಗೆಯಿರಿ';
  const photos = document.createElement('div');
  audio.before(button, photos);
  audio.form.addEventListener('reset', () => photos.replaceChildren());
  button.onclick = () => {
    if (photos.querySelectorAll('input').length + audio.files.length >= 4) {
      alert('Up to four attachments per complaint.'); return;
    }
    const field = document.createElement('input');
    field.type = 'file';
    field.name = 'attachments';
    field.accept = 'application/x-gramaphone-complaint';
    field.hidden = true;
    const row = document.createElement('div');
    row.append(field);
    photos.append(row);
    field.oncancel = () => row.remove();
    field.onchange = () => {
      if (!field.files.length) { row.remove(); return; }
      const remove = document.createElement('button');
      remove.type = 'button';
      remove.textContent = 'Remove / ತೆಗೆದುಹಾಕಿ';
      remove.onclick = () => row.remove();
      row.append(document.createTextNode(field.files[0].name + ' '), remove);
    };
    field.click();
  };
})();
''';

const _datePlaceholderScript = r'''
(function () {
  var styleId = 'pdo-date-placeholder-style';
  if (!document.getElementById(styleId)) {
    var style = document.createElement('style');
    style.id = styleId;
    style.textContent =
        '.pdo-date-field-wrap{position:relative;display:block;width:100%;min-width:0}' +
        '.pdo-date-field-wrap>input[type=date]{width:100%;box-sizing:border-box}' +
        '.pdo-date-placeholder{position:absolute;top:50%;transform:translateY(-50%);' +
        'pointer-events:none;white-space:nowrap;color:#737373;font:inherit;z-index:1}' +
        '.pdo-date-placeholder[hidden]{display:none!important}';
    document.head.appendChild(style);
  }

  function syncPlaceholders() {
    document.querySelectorAll('input[type="date"]').forEach(function (input) {
      var wrapper = input.parentElement;
      if (!wrapper || !wrapper.classList.contains('pdo-date-field-wrap')) {
        wrapper = document.createElement('span');
        wrapper.className = 'pdo-date-field-wrap';
        input.parentNode.insertBefore(wrapper, input);
        wrapper.appendChild(input);

        var placeholder = document.createElement('span');
        placeholder.className = 'pdo-date-placeholder';
        placeholder.textContent = input.getAttribute('placeholder') || 'Select date';
        placeholder.style.left = getComputedStyle(input).paddingLeft;
        placeholder.style.fontSize = getComputedStyle(input).fontSize;
        wrapper.appendChild(placeholder);
      }

      var label = wrapper.querySelector('.pdo-date-placeholder');
      if (label) {
        label.hidden = input.value !== '';
      }
    });
  }

  syncPlaceholders();
  document.addEventListener('input', syncPlaceholders, true);
  document.addEventListener('change', syncPlaceholders, true);
  document.addEventListener('click', function () {
    window.setTimeout(syncPlaceholders, 0);
  }, true);
})();
''';

class PortalScreen extends StatefulWidget {
  const PortalScreen({
    super.key,
    required this.uri,
  });

  final Uri? uri;

  @override
  State<PortalScreen> createState() => _PortalScreenState();
}

class _PortalScreenState extends State<PortalScreen> {
  late final WebViewController _controller;
  late final Uri? _uri;
  bool _isLoading = true;
  String? _errorMessage;

  @override
  void initState() {
    super.initState();
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
    _uri = widget.uri;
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
      final platformController = _controller.platform;
      if (platformController is AndroidWebViewController) {
        await platformController.setOnShowFileSelector(_selectFiles);
      }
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
          onPageFinished: (url) async {
            final pageUri = Uri.tryParse(url);
            if (pageUri?.scheme == uri.scheme &&
                pageUri?.host == uri.host &&
                pageUri?.port == uri.port) {
              try {
                await _controller.runJavaScript(_datePlaceholderScript);
                if (pageUri == _uri && pageUri?.scheme == 'https') {
                  await _controller.runJavaScript(_photoControls);
                }
              } catch (error, stackTrace) {
                FlutterError.reportError(
                  FlutterErrorDetails(
                    exception: error,
                    stack: stackTrace,
                    library: 'CRM portal WebView',
                    context: ErrorDescription(
                      'while adding date filter placeholders',
                    ),
                  ),
                );
              }
            }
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
            final isPortalOrigin =
                destination?.scheme == uri.scheme &&
                destination?.host == uri.host &&
                destination?.port == uri.port;
            return isHttps || isPortalOrigin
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
          _errorMessage = 'Could not load the page: $error';
        });
      }
    }
  }

  Future<List<String>> _selectFiles(FileSelectorParams params) async {
    if (params.mode == FileSelectorMode.save) return const [];

    const photoTypes = {
      'application/x-gramaphone-complaint': 'Complaint photo',
      'application/x-gramaphone-before': 'Before work',
      'application/x-gramaphone-after': 'After work',
    };
    final kind = params.acceptTypes.length == 1
        ? photoTypes[params.acceptTypes.first]
        : null;
    if (kind != null) {
      final page = Uri.tryParse(await _controller.currentUrl() ?? '');
      if (page != _uri || page?.scheme != 'https') return const [];
      return await _filePickerChannel.invokeListMethod<String>(
            'capturePhoto', {'label': kind},
          ) ?? const [];
    }

    final selectedFiles = await _filePickerChannel.invokeListMethod<String>(
      'pickFiles',
      {
        'allowMultiple': params.mode == FileSelectorMode.openMultiple,
        'acceptTypes': params.acceptTypes,
      },
    );
    return selectedFiles ?? const [];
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
          _errorMessage = 'Could not load the page: $error';
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final uri = _uri;
    final theme = Theme.of(context);
    final isDark = theme.brightness == Brightness.dark;
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle(
        statusBarColor: theme.colorScheme.primary,
        statusBarIconBrightness: isDark ? Brightness.dark : Brightness.light,
        statusBarBrightness: isDark ? Brightness.light : Brightness.dark,
      ),
      child: Scaffold(
        backgroundColor: theme.colorScheme.primary,
        body: SafeArea(
          top: true,
          bottom: false,
          child: uri == null
              ? const _PortalMessage(
                  icon: Icons.link_off,
                  title: 'Portal URL is invalid',
                  message:
                      'Use an HTTPS portal address, then restart the app.',
                )
              : _errorMessage != null
              ? _PortalMessage(
                  icon: Icons.cloud_off,
                  title: 'Unable to open portal',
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
                        color: theme.colorScheme.surface.withValues(alpha: 0.8),
                        shape: const CircleBorder(),
                        child: IconButton(
                          onPressed: _retry,
                          tooltip: 'Reload page',
                          icon: const Icon(Icons.refresh),
                        ),
                      ),
                    ),
                  ],
                ),
        ),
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
