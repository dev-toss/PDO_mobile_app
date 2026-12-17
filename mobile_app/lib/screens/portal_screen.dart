import 'package:flutter/material.dart';

import 'dart:convert';

import '../app_config.dart';

import 'package:flutter/services.dart';

import 'officer_login_screen.dart';

import 'package:webview_flutter/webview_flutter.dart';
import 'package:webview_flutter_android/webview_flutter_android.dart';

const _filePickerChannel = MethodChannel('pdo.crm/file_picker');

const _mobileCitizenMarkerScript = r'''
(() => {
  document.cookie = 'pdo_mobile_app=1; Path=/; Secure; SameSite=Lax';
  const header = document.querySelector('body > header');
  if (header) header.remove();
})();
''';

// Enhance the existing upload fields; the portal still submits its usual multipart form.
const _photoControls = r'''
(() => {
  const isKannada = new URLSearchParams(location.search).get('lang') === 'kn'
    || document.documentElement.lang === 'kn';
  const label = (english, kannada) => isKannada ? kannada : english;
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
  audio.multiple = false;
  audio.style.display = 'none';
  const voiceLabel = audio.labels[0];
  voiceLabel.remove();
  const button = document.createElement('button');
  button.type = 'button';
  button.id = 'gram-photo-button';
  button.textContent = 'Take/upload photo / ಫೋಟೋ ತೆಗೆಯಿರಿ/ಅಪ್‌ಲೋಡ್ ಮಾಡಿ';
  const photoBox = document.createElement('div');
  photoBox.id = 'gramaphone-photo-box';
  Object.assign(photoBox.style, {
    border: '1px solid #d7c9da', borderRadius: '8px',
    padding: '10px', margin: '10px 0', background: '#fff'
  });
  Object.assign(button.style, {
    display: 'block', width: '100%', padding: '14px 16px',
    border: '1px solid #d7c9da', borderRadius: '8px',
    background: '#fff', color: '#431447', font: 'inherit',
    fontWeight: '650', cursor: 'pointer', textAlign: 'center'
  });
  const photos = document.createElement('div');
  Object.assign(photos.style, { marginTop: '8px' });
  photoBox.append(button, photos);
  const voiceBox = document.createElement('div');
  voiceBox.id = 'gramaphone-voice-box';
  Object.assign(voiceBox.style, {
    border: '1px solid #d7c9da', borderRadius: '8px',
    padding: '10px', margin: '10px 0', background: '#fff'
  });
  const description = document.getElementById('description');
  const descriptionField = description?.closest('.field');
  if (descriptionField) {
    descriptionField.before(photoBox);
  } else {
    audio.before(photoBox);
  }
  audio.before(voiceBox);
  audio.form.addEventListener('reset', () => {
    photos.replaceChildren();
    voicePreview.replaceChildren();
  });
  const voiceButton = document.createElement('button');
  voiceButton.type = 'button';
  voiceButton.textContent = 'Record voice note / ಧ್ವನಿ ಟಿಪ್ಪಣಿ';
  voiceButton.style.cssText = button.style.cssText;
  voiceButton.id = 'gram-voice-button';
  const voicePreview = document.createElement('div');
  voicePreview.id = 'gram-voice-preview';
  Object.assign(voicePreview.style, { marginTop: '8px' });
  voiceBox.append(voiceButton, voicePreview);
  voiceButton.onclick = () => {
    if (voicePreview.querySelector('audio')) {
      alert('Only one voice note is allowed per complaint.');
      return;
    }
    const field = document.createElement('input');
    field.type = 'file';
    field.name = 'attachments';
    field.accept = 'application/x-gramaphone-voice';
    field.hidden = true;
    audio.before(field);
    field.oncancel = () => field.remove();
    field.onchange = () => {
      if (!field.files.length) { field.remove(); return; }
      voicePreview.replaceChildren();
      const player = document.createElement('audio');
      player.controls = true;
      player.src = URL.createObjectURL(field.files[0]);
      player.style.width = '100%';
      const remove = document.createElement('button');
      remove.type = 'button';
      remove.textContent = 'Delete recording / ಧ್ವನಿ ಅಳಿಸಿ';
      remove.onclick = () => {
        URL.revokeObjectURL(player.src);
        field.remove();
        voicePreview.replaceChildren();
      };
      voicePreview.append(player, remove);
    };
    field.click();
  };
  const before = document.getElementById('mBeforeImage');
  const after = document.getElementById('mAfterImage');
  if (before && before.labels[0]) before.labels[0].textContent = label('Take before photo', '\u0cae\u0ccb\u0ca6\u0cb2\u0cc1 \u0cab\u0ccb\u0c9f\u0ccb \u0ca4\u0cc6\u0c97\u0cc6\u0caf\u0cbf\u0cb0\u0cbf');
  if (after && after.labels[0]) after.labels[0].textContent = label('Take after photo', '\u0ca8\u0c82\u0ca4\u0cb0 \u0cab\u0ccb\u0c9f\u0ccb \u0ca4\u0cc6\u0c97\u0cc6\u0caf\u0cbf\u0cb0\u0cbf');
  button.textContent = label('Take/upload photo', '\u0cab\u0ccb\u0c9f\u0ccb \u0ca4\u0cc6\u0c97\u0cc6\u0caf\u0cbf\u0cb0\u0cbf/\u0c85\u0caa\u0ccd\u0cb2\u0ccb\u0ca1\u0ccd \u0cae\u0cbe\u0ca1\u0cbf');
  voiceButton.textContent = label('Record voice note', '\u0ca7\u0ccd\u0cb5\u0ca8\u0cbf \u0c9f\u0cbf\u0caa\u0ccd\u0caa\u0ca3\u0cbf');
  new MutationObserver(() => {
    voicePreview.querySelectorAll('button').forEach((item) => {
      if (item !== voiceButton) item.textContent = label('Delete recording', '\u0ca7\u0ccd\u0cb5\u0ca8\u0cbf\u0caf\u0ca8\u0ccd\u0ca8\u0cc1 \u0ca4\u0cc6\u0c97\u0cc6\u0caf\u0cbf');
    });
    photos.querySelectorAll('button').forEach((item) => {
      item.textContent = label('Remove', '\u0ca4\u0cc6\u0c97\u0cc6\u0ca6\u0cc1\u0cb9\u0cbe\u0c95\u0cbf');
    });
  }).observe(voicePreview, {childList: true, subtree: true});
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
      const preview = document.createElement('img');
      preview.src = URL.createObjectURL(field.files[0]);
      preview.style.cssText =
          'display:block;width:100%;max-height:180px;object-fit:contain;' +
          'margin-bottom:8px;border-radius:6px';
      const remove = document.createElement('button');
      remove.type = 'button';
      remove.textContent = 'Remove / ತೆಗೆದುಹಾಕಿ';
      remove.onclick = () => row.remove();
      row.append(preview, document.createTextNode(field.files[0].name + ' '), remove);
    };
    field.click();
  };
})();
''';

const _datePlaceholderScript = r'''
(() => {
  const styleId = 'pdo-date-placeholder-style';
  if (!document.getElementById(styleId)) {
    const style = document.createElement('style');
    style.id = styleId;
    style.textContent =
      '.pdo-date-field-wrap{position:relative;display:block;width:100%;min-width:0}' +
      '.pdo-date-field-wrap>input[type=date]{width:100%;box-sizing:border-box}' +
      '.pdo-date-field-wrap>input[type=date].pdo-date-empty{color:transparent}' +
      '.pdo-date-placeholder{position:absolute;top:50%;transform:translateY(-50%);' +
      'pointer-events:none;white-space:nowrap;color:#737373;font:inherit;z-index:1}' +
      '.pdo-date-placeholder[hidden]{display:none!important}';
    document.head.appendChild(style);
  }
  function syncPlaceholders() {
    document.querySelectorAll('input[type="date"]').forEach((input) => {
      let wrapper = input.parentElement;
      if (!wrapper || !wrapper.classList.contains('pdo-date-field-wrap')) {
        wrapper = document.createElement('span');
        wrapper.className = 'pdo-date-field-wrap';
        input.parentNode.insertBefore(wrapper, input);
        wrapper.appendChild(input);
        const placeholder = document.createElement('span');
        placeholder.className = 'pdo-date-placeholder';
        placeholder.textContent = input.getAttribute('placeholder') || 'Select date';
        placeholder.style.left = getComputedStyle(input).paddingLeft;
        placeholder.style.fontSize = getComputedStyle(input).fontSize;
        wrapper.appendChild(placeholder);
      }
      const empty = input.value === '';
      input.classList.toggle('pdo-date-empty', empty);
      const placeholder = wrapper.querySelector('.pdo-date-placeholder');
      if (placeholder) placeholder.hidden = !empty;
    });
  }
  syncPlaceholders();
  document.addEventListener('input', syncPlaceholders, true);
  document.addEventListener('change', syncPlaceholders, true);
})();
''';

const _attachmentViewerScript = r'''
(() => {
  if (window.__gramaphoneAttachmentViewerInstalled) return;
  window.__gramaphoneAttachmentViewerInstalled = true;
  const close = () => {
    const viewer = document.getElementById('gramaphone-attachment-viewer');
    viewer?.querySelectorAll('audio').forEach(player => {
      player.pause();
      player.removeAttribute('src');
      player.load();
    });
    viewer?.remove();
  };
  window.open = (url) => {
    close();
    const overlay = document.createElement('div');
    overlay.id = 'gramaphone-attachment-viewer';
    overlay.innerHTML =
      '<div class="gramaphone-viewer-bar">' +
      '<span>Attachment / ಲಗತ್ತು</span>' +
      '<button type="button" aria-label="Close attachment">×</button></div>' +
      '<div class="gramaphone-viewer-body"></div>';
    Object.assign(overlay.style, {
      position: 'fixed', inset: '0', zIndex: '2147483647',
      background: '#19131a', display: 'flex', flexDirection: 'column'
    });
    const bar = overlay.querySelector('.gramaphone-viewer-bar');
    Object.assign(bar.style, {
      minHeight: '56px', padding: '0 16px', display: 'flex',
      alignItems: 'center', justifyContent: 'space-between',
      background: '#431447', color: '#fff', fontSize: '18px',
      fontWeight: '700'
    });
    const button = bar.querySelector('button');
    Object.assign(button.style, {
      border: '0', background: 'transparent', color: '#ffb91b',
      fontSize: '36px', lineHeight: '1', cursor: 'pointer'
    });
    button.onclick = close;
    overlay.onclick = (event) => { if (event.target === overlay) close(); };
    const body = overlay.querySelector('.gramaphone-viewer-body');
    Object.assign(body.style, {
      flex: '1', display: 'flex', alignItems: 'center',
      justifyContent: 'center', overflow: 'auto', padding: '12px'
    });
    const target = new URL(url, document.baseURI);
    const filename = target.searchParams.get('link') || target.pathname;
    const isAudio = /\.(m4a|mp4|mp3|wav|ogg|webm|3gp|aac)$/i.test(filename);
    const media = document.createElement(isAudio ? 'audio' : 'img');
    if (isAudio) {
      media.controls = true;
      media.preload = 'metadata';
      media.setAttribute('aria-label', 'Voice note');
      media.style.width = '100%';
    } else {
      media.alt = 'Attachment preview';
      Object.assign(media.style, {maxWidth: '100%', maxHeight: '100%', objectFit: 'contain'});
    }
    media.onerror = () => {
      if (body.querySelector('[role="alert"]')) return;
      const notice = document.createElement('p');
      notice.setAttribute('role', 'alert');
      notice.style.color = '#fff';
      notice.textContent = 'Unable to load this attachment. Please close and reopen it.';
      body.append(notice);
    };
    media.src = target.href;
    body.append(media);
    document.body.appendChild(overlay);
  };
})();
''';

class PortalScreen extends StatefulWidget {
  const PortalScreen({
    super.key,
    required this.uri,
    this.kannada = false,
    this.officerDashboard = false,
  });
  final bool officerDashboard;
  final bool kannada;

  final Uri? uri;

  @override
  State<PortalScreen> createState() => _PortalScreenState();
}

class _PortalScreenState extends State<PortalScreen> {
  late final WebViewController _controller;
  late final Uri? _uri;
  bool _isLoading = true;
  String? _errorMessage;
  bool _loggingOut = false;

  Future<void> _logout() async {
    if (_loggingOut) return;
    setState(() => _loggingOut = true);
    try {
      final result = await _filePickerChannel.invokeMethod<String>(
        'officerLogout',
        {'endpoint': AppConfig.officerAuthUri.toString()},
      );
      if (result == null || jsonDecode(result)['success'] != true) {
        throw StateError('Logout failed');
      }
      if (!mounted) return;
      Navigator.of(context).pushReplacement(
        MaterialPageRoute<void>(
          builder: (_) => OfficerLoginScreen(
            kannada: widget.kannada,
            restoreSession: false,
          ),
        ),
      );
    } catch (_) {
      if (mounted) {
        setState(() => _loggingOut = false);
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(
              widget.kannada
                  ? 'ನಿರ್ಗಮಿಸಲು ಸಾಧ್ಯವಾಗಲಿಲ್ಲ. ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.'
                  : 'Could not log out. Please try again.',
            ),
          ),
        );
      }
    }
  }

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
      await _controller.addJavaScriptChannel(
        'GramaphoneOfficer',
        onMessageReceived: (message) {
          if (message.message == 'logout' && mounted) {
            Navigator.of(context).pushReplacement(
              MaterialPageRoute<void>(
                builder: (_) => OfficerLoginScreen(
                  kannada: widget.kannada,
                  restoreSession: false,
                ),
              ),
            );
          }
        },
      );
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
                await _controller.runJavaScript(_attachmentViewerScript);
                if (pageUri?.path.endsWith('/citizen.html') == true) {
                  await _controller.runJavaScript(_mobileCitizenMarkerScript);
                }
                if (pageUri?.scheme == 'https') {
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
    if (params.acceptTypes.any(
      (type) =>
          type == 'application/x-gramaphone-voice' || type.startsWith('audio/'),
    )) {
      final page = Uri.tryParse(await _controller.currentUrl() ?? '');
      if (page != _uri || page?.scheme != 'https') return const [];
      return await _filePickerChannel.invokeListMethod<String>(
            'recordVoiceNote',
          ) ??
          const [];
    }
    if (kind != null) {
      final page = Uri.tryParse(await _controller.currentUrl() ?? '');
      if (page != _uri || page?.scheme != 'https') return const [];
      if (!mounted) return const [];
      final source = await showDialog<String>(
        context: context,
        builder: (dialogContext) => AlertDialog(
          title: Text(
            widget.kannada ? 'ಫೋಟೋ ಆಯ್ಕೆಮಾಡಿ' : 'Choose photo source',
          ),
          content: Text(
            widget.kannada
                ? 'ಕ್ಯಾಮೆರಾ ಅಥವಾ ಗ್ಯಾಲರಿಯಿಂದ ಫೋಟೋ ಆಯ್ಕೆಮಾಡಿ.'
                : 'Choose camera or gallery/file manager.',
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(dialogContext).pop('camera'),
              child: Text(widget.kannada ? 'ಕ್ಯಾಮೆರಾ' : 'Camera'),
            ),
            TextButton(
              onPressed: () => Navigator.of(dialogContext).pop('gallery'),
              child: Text(widget.kannada ? 'ಗ್ಯಾಲರಿ' : 'Gallery / Files'),
            ),
          ],
        ),
      );
      if (source == 'camera') {
        return await _filePickerChannel.invokeListMethod<String>(
              'capturePhoto',
              {'label': kind},
            ) ??
            const [];
      }
      if (source == 'gallery') {
        return await _filePickerChannel.invokeListMethod<String>('pickFiles', {
              'allowMultiple': false,
              'acceptTypes': ['image/*'],
            }) ??
            const [];
      }
      return const [];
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
        appBar: AppBar(
          automaticallyImplyLeading: false,
          leading: IconButton(
            tooltip: widget.kannada ? 'ಹಿಂದೆ' : 'Back',
            icon: const Icon(Icons.arrow_back),
            onPressed: () => Navigator.of(context).maybePop(),
          ),
          actions: [
            if (widget.officerDashboard)
              TextButton.icon(
                onPressed: _loggingOut ? null : _logout,
                icon: const Icon(Icons.logout),
                label: Text(widget.kannada ? 'ನಿರ್ಗಮಿಸಿ' : 'Log out'),
                style: TextButton.styleFrom(
                  foregroundColor: theme.colorScheme.onPrimary,
                ),
              ),
            IconButton(
              tooltip: widget.kannada ? 'ಮುಖಪುಟ' : 'Home',
              icon: const Icon(Icons.home_outlined),
              onPressed: () =>
                  Navigator.of(context).popUntil((route) => route.isFirst),
            ),
          ],
        ),
        backgroundColor: theme.colorScheme.primary,
        body: SafeArea(
          top: true,
          bottom: false,
          child: uri == null
              ? const _PortalMessage(
                  icon: Icons.link_off,
                  title: 'Portal URL is invalid',
                  message: 'Use an HTTPS portal address, then restart the app.',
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
