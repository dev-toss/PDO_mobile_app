import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

enum _CitizenPage {
  language,
  aadhaar,
  aadhaarOtp,
  mobile,
  mobileOtp,
  home,
  categories,
  location,
  evidence,
  description,
  submitted,
  tracking,
}

enum _DemoStatus { logged, inProgress, resolved, confirmed, reopened }

enum _TimelineKind {
  submitted,
  seen,
  workStarted,
  resolved,
  confirmed,
  reopened,
}

class _TimelineEvent {
  const _TimelineEvent(this.kind, this.time);

  final _TimelineKind kind;
  final DateTime time;
}

class _DemoComplaint {
  _DemoComplaint({
    required this.id,
    required this.category,
    required this.taluk,
    required this.gramPanchayat,
    required this.description,
    required this.status,
    required this.createdAt,
    required this.history,
    this.photoCapturedAt,
    this.voiceSeconds,
  });

  final String id;
  final String category;
  final String taluk;
  final String gramPanchayat;
  final String description;
  final DateTime createdAt;
  final DateTime? photoCapturedAt;
  final int? voiceSeconds;
  _DemoStatus status;
  final List<_TimelineEvent> history;
}

class CitizenFlowScreen extends StatefulWidget {
  const CitizenFlowScreen({super.key});

  @override
  State<CitizenFlowScreen> createState() => _CitizenFlowScreenState();
}

class _CitizenFlowScreenState extends State<CitizenFlowScreen> {
  static const _areas = <String, List<String>>{
    'Channapatna': ['Hosahalli', 'Kodihalli'],
    'Ramanagara': ['Bidadi'],
  };

  static const _categories = <String, IconData>{
    'Water': Icons.water_drop_outlined,
    'Road': Icons.add_road,
    'Streetlight': Icons.lightbulb_outline,
    'Sanitation': Icons.cleaning_services_outlined,
  };

  final _aadhaarController = TextEditingController();
  final _aadhaarOtpController = TextEditingController();
  final _mobileController = TextEditingController();
  final _mobileOtpController = TextEditingController();
  final _descriptionController = TextEditingController();

  final List<_DemoComplaint> _complaints = [];
  final Set<String> _aadhaarVerifiedMobiles = {};
  _CitizenPage _page = _CitizenPage.language;
  _DemoComplaint? _selectedComplaint;
  String _category = '';
  String? _taluk;
  String? _gramPanchayat;
  String _aadhaarDigits = '';
  String? _aadhaarError;
  String? _otpError;
  bool _consentGiven = false;
  bool _isKannada = false;
  bool _returningCitizen = false;
  bool _photoCaptured = false;
  DateTime? _photoCapturedAt;
  bool _isRecording = false;
  int _remainingSeconds = 60;
  int? _voiceSeconds;
  int _nextTicketNumber = 1045;
  Timer? _recordingTimer;

  @override
  void initState() {
    super.initState();
    final now = DateTime.now();
    _complaints.addAll([
      _DemoComplaint(
        id: 'GP-1041',
        category: 'Road',
        taluk: 'Channapatna',
        gramPanchayat: 'Hosahalli',
        description: 'ನಮ್ಮ ಗ್ರಾಮದ ಮುಖ್ಯ ರಸ್ತೆಯಲ್ಲಿ ದೊಡ್ಡ ಗುಂಡಿ ಬಿದ್ದಿದೆ, ಮಳೆಯಲ್ಲಿ ಅಪಘಾತದ ಅಪಾಯವಿದೆ.',
        status: _DemoStatus.inProgress,
        createdAt: now.subtract(const Duration(days: 5)),
        history: [
          _TimelineEvent(
            _TimelineKind.submitted,
            now.subtract(const Duration(days: 5, hours: 2)),
          ),
          _TimelineEvent(
            _TimelineKind.seen,
            now.subtract(const Duration(days: 5, hours: 1)),
          ),
          _TimelineEvent(
            _TimelineKind.workStarted,
            now.subtract(const Duration(days: 4)),
          ),
        ],
        voiceSeconds: 41,
      ),
      _DemoComplaint(
        id: 'GP-1038',
        category: 'Water',
        taluk: 'Channapatna',
        gramPanchayat: 'Hosahalli',
        description: 'ಕೊಳವೆ ಬಾವಿಯ ನೀರು ಎರಡು ದಿನಗಳಿಂದ ಬರುತ್ತಿಲ್ಲ.',
        status: _DemoStatus.resolved,
        createdAt: now.subtract(const Duration(days: 10)),
        history: [
          _TimelineEvent(
            _TimelineKind.submitted,
            now.subtract(const Duration(days: 10)),
          ),
          _TimelineEvent(
            _TimelineKind.seen,
            now.subtract(const Duration(days: 9, hours: 22)),
          ),
          _TimelineEvent(
            _TimelineKind.workStarted,
            now.subtract(const Duration(days: 9)),
          ),
          _TimelineEvent(
            _TimelineKind.resolved,
            now.subtract(const Duration(days: 8)),
          ),
        ],
      ),
      _DemoComplaint(
        id: 'GP-1044',
        category: 'Streetlight',
        taluk: 'Channapatna',
        gramPanchayat: 'Kodihalli',
        description: 'ಶಾಲೆಯ ಬಳಿಯ ಬೀದಿ ದೀಪ ಉರಿಯುತ್ತಿಲ್ಲ.',
        status: _DemoStatus.logged,
        createdAt: now.subtract(const Duration(days: 1)),
        history: [
          _TimelineEvent(
            _TimelineKind.submitted,
            now.subtract(const Duration(days: 1)),
          ),
        ],
      ),
    ]);
  }

  @override
  void dispose() {
    _recordingTimer?.cancel();
    _aadhaarController.dispose();
    _aadhaarOtpController.dispose();
    _mobileController.dispose();
    _mobileOtpController.dispose();
    _descriptionController.dispose();
    super.dispose();
  }

  String _text(String english, String kannada) =>
      _isKannada ? kannada : english;

  String get _pageTitle => switch (_page) {
    _CitizenPage.language => 'Gram Complaint',
    _CitizenPage.aadhaar ||
    _CitizenPage.aadhaarOtp => _text('Aadhaar verification', 'ಆಧಾರ್ ಪರಿಶೀಲನೆ'),
    _CitizenPage.mobile => _text('Citizen sign in', 'ನಾಗರಿಕರ ಲಾಗಿನ್'),
    _CitizenPage.mobileOtp => _text(
      'Verify mobile number',
      'ಮೊಬೈಲ್ ಸಂಖ್ಯೆ ಪರಿಶೀಲಿಸಿ',
    ),
    _CitizenPage.home => _text('My complaints', 'ನನ್ನ ದೂರುಗಳು'),
    _CitizenPage.categories ||
    _CitizenPage.location ||
    _CitizenPage.evidence ||
    _CitizenPage.description => _text('New complaint', 'ಹೊಸ ದೂರು'),
    _CitizenPage.submitted => _text('Complaint submitted', 'ದೂರು ಸಲ್ಲಿಸಲಾಗಿದೆ'),
    _CitizenPage.tracking => _selectedComplaint?.id ?? 'Complaint',
  };

  void _goBack() {
    switch (_page) {
      case _CitizenPage.language:
      case _CitizenPage.home:
        Navigator.of(context).pop();
      case _CitizenPage.aadhaar:
        setState(() => _page = _CitizenPage.mobile);
      case _CitizenPage.aadhaarOtp:
        setState(() {
          _aadhaarError = null;
          _page = _CitizenPage.aadhaar;
        });
      case _CitizenPage.mobile:
        setState(() => _page = _CitizenPage.language);
      case _CitizenPage.mobileOtp:
        setState(() {
          _otpError = null;
          _page = _CitizenPage.mobile;
        });
      case _CitizenPage.categories:
        setState(() => _page = _CitizenPage.home);
      case _CitizenPage.location:
        setState(() => _page = _CitizenPage.categories);
      case _CitizenPage.evidence:
        setState(() => _page = _CitizenPage.location);
      case _CitizenPage.description:
        setState(() => _page = _CitizenPage.evidence);
      case _CitizenPage.submitted:
      case _CitizenPage.tracking:
        setState(() => _page = _CitizenPage.home);
    }
  }

  void _selectLanguage(bool kannada) {
    setState(() {
      _isKannada = kannada;
      _page = _CitizenPage.mobile;
    });
  }

  void _sendAadhaarOtp() {
    if (_aadhaarDigits == '111111111111') {
      setState(() {
        _aadhaarError = _text(
          'Demo duplicate-account check. Try another dummy number.',
          'ಡೆಮೊ ಖಾತೆ ನಕಲು ಪರಿಶೀಲನೆ. ಬೇರೆ ಕಾಲ್ಪನಿಕ ಸಂಖ್ಯೆಯನ್ನು ಬಳಸಿ.',
        );
      });
      return;
    }
    setState(() {
      _aadhaarError = null;
      _aadhaarController.clear();
      _aadhaarDigits = '';
      _consentGiven = false;
      _page = _CitizenPage.aadhaarOtp;
    });
  }

  void _verifyAadhaarOtp() {
    if (_aadhaarOtpController.text != '123456') {
      setState(() {
        _otpError = _text(
          'Incorrect demo OTP. Use 123456.',
          'ತಪ್ಪಾದ ಡೆಮೊ ಒಟಿಪಿ. 123456 ಬಳಸಿ.',
        );
      });
      return;
    }
    setState(() {
      _otpError = null;
      _aadhaarOtpController.clear();
      _aadhaarVerifiedMobiles.add(_mobileController.text);
      _returningCitizen = false;
      _page = _CitizenPage.home;
    });
  }

  void _sendMobileOtp() {
    if (_mobileController.text.length != 10) return;
    setState(() {
      _otpError = null;
      _page = _CitizenPage.mobileOtp;
    });
  }

  void _verifyMobileOtp() {
    if (_mobileOtpController.text != '123456') {
      setState(() {
        _otpError = _text(
          'Incorrect demo OTP. Use 123456.',
          'ತಪ್ಪಾದ ಡೆಮೊ ಒಟಿಪಿ. 123456 ಬಳಸಿ.',
        );
      });
      return;
    }
    final wasAadhaarVerified = _aadhaarVerifiedMobiles.contains(
      _mobileController.text,
    );
    setState(() {
      _otpError = null;
      _mobileOtpController.clear();
      _returningCitizen = wasAadhaarVerified;
      _page = wasAadhaarVerified ? _CitizenPage.home : _CitizenPage.aadhaar;
    });
  }

  void _logOut() {
    setState(() {
      _mobileController.clear();
      _mobileOtpController.clear();
      _returningCitizen = false;
      _page = _CitizenPage.mobile;
    });
  }

  void _startComplaint() {
    setState(() {
      _category = '';
      _taluk = null;
      _gramPanchayat = null;
      _photoCaptured = false;
      _photoCapturedAt = null;
      _voiceSeconds = null;
      _remainingSeconds = 60;
      _descriptionController.clear();
      _page = _CitizenPage.categories;
    });
  }

  void _toggleRecording() {
    if (_isRecording) {
      _recordingTimer?.cancel();
      setState(() {
        _isRecording = false;
        _voiceSeconds = (60 - _remainingSeconds).clamp(1, 60);
      });
      return;
    }

    setState(() {
      _isRecording = true;
      _remainingSeconds = 60;
      _voiceSeconds = null;
    });
    _recordingTimer = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (!mounted) {
        timer.cancel();
        return;
      }
      setState(() {
        _remainingSeconds--;
        if (_remainingSeconds <= 0) {
          timer.cancel();
          _isRecording = false;
          _voiceSeconds = 60;
        }
      });
    });
  }

  void _submitComplaint() {
    final now = DateTime.now();
    final complaint = _DemoComplaint(
      id: 'GP-${_nextTicketNumber++}',
      category: _category,
      taluk: _taluk!,
      gramPanchayat: _gramPanchayat!,
      description: _descriptionController.text.trim().isEmpty
          ? _text('No description provided.', 'ವಿವರಣೆ ನೀಡಿಲ್ಲ.')
          : _descriptionController.text.trim(),
      status: _DemoStatus.logged,
      createdAt: now,
      photoCapturedAt: _photoCapturedAt,
      voiceSeconds: _voiceSeconds,
      history: [_TimelineEvent(_TimelineKind.submitted, now)],
    );
    setState(() {
      _complaints.insert(0, complaint);
      _selectedComplaint = complaint;
      _page = _CitizenPage.submitted;
    });
  }

  void _openComplaint(_DemoComplaint complaint) {
    setState(() {
      _selectedComplaint = complaint;
      _page = _CitizenPage.tracking;
    });
  }

  void _updateComplaintStatus(_DemoStatus status) {
    final complaint = _selectedComplaint;
    if (complaint == null) return;
    setState(() {
      complaint.status = status;
      complaint.history.add(
        _TimelineEvent(switch (status) {
          _DemoStatus.confirmed => _TimelineKind.confirmed,
          _DemoStatus.reopened => _TimelineKind.reopened,
          _ => _TimelineKind.resolved,
        }, DateTime.now()),
      );
    });
  }

  String _categoryName(String category) => switch (category) {
    'Water' => _text('Water', 'ನೀರು'),
    'Road' => _text('Road', 'ರಸ್ತೆ'),
    'Streetlight' => _text('Streetlight', 'ಬೀದಿ ದೀಪ'),
    'Sanitation' => _text('Sanitation', 'ನೈರ್ಮಲ್ಯ'),
    _ => category,
  };

  String _statusName(_DemoStatus status) => switch (status) {
    _DemoStatus.logged => _text('Logged', 'ದಾಖಲಾಗಿದೆ'),
    _DemoStatus.inProgress => _text('In progress', 'ಪ್ರಗತಿಯಲ್ಲಿದೆ'),
    _DemoStatus.resolved => _text('Resolved', 'ಪರಿಹರಿಸಲಾಗಿದೆ'),
    _DemoStatus.confirmed => _text('Confirmed', 'ದೃಢಪಡಿಸಲಾಗಿದೆ'),
    _DemoStatus.reopened => _text('Reopened', 'ಮರುತೆರೆಯಲಾಗಿದೆ'),
  };

  Color _statusColor(_DemoStatus status, BuildContext context) =>
      switch (status) {
        _DemoStatus.logged => const Color(0xFFB7791F),
        _DemoStatus.inProgress => const Color(0xFF3B7DDD),
        _DemoStatus.resolved ||
        _DemoStatus.confirmed => const Color(0xFF2E8B57),
        _DemoStatus.reopened => Theme.of(context).colorScheme.error,
      };

  String _eventName(_TimelineKind kind) => switch (kind) {
    _TimelineKind.submitted => _text(
      'Complaint submitted',
      'ದೂರು ಸಲ್ಲಿಸಲಾಗಿದೆ',
    ),
    _TimelineKind.seen => _text('Seen by PDO', 'ಪಿಡಿಒ ನೋಡಿದ್ದಾರೆ'),
    _TimelineKind.workStarted => _text('Work started', 'ಕೆಲಸ ಪ್ರಾರಂಭವಾಗಿದೆ'),
    _TimelineKind.resolved => _text('Resolved by PDO', 'ಪಿಡಿಒ ಪರಿಹರಿಸಿದ್ದಾರೆ'),
    _TimelineKind.confirmed => _text(
      'Confirmed by citizen',
      'ನಾಗರಿಕರು ದೃಢಪಡಿಸಿದ್ದಾರೆ',
    ),
    _TimelineKind.reopened => _text(
      'Reopened by citizen',
      'ನಾಗರಿಕರು ಮರುತೆರೆದಿದ್ದಾರೆ',
    ),
  };

  String _formatDate(DateTime date) {
    final local = date.toLocal();
    final month = const [
      'Jan',
      'Feb',
      'Mar',
      'Apr',
      'May',
      'Jun',
      'Jul',
      'Aug',
      'Sep',
      'Oct',
      'Nov',
      'Dec',
    ][local.month - 1];
    final day = local.day.toString().padLeft(2, '0');
    final hour = local.hour.toString().padLeft(2, '0');
    final minute = local.minute.toString().padLeft(2, '0');
    return '$day $month ${local.year} · $hour:$minute';
  }

  String _pdoFor(String gp) => switch (gp) {
    'Hosahalli' => 'Smt. Lakshmi N',
    'Kodihalli' => 'Sri Mahesh B',
    'Bidadi' => 'Smt. Divya S',
    _ => 'Demo PDO',
  };

  String _eoFor(String taluk) =>
      taluk == 'Channapatna' ? 'Sri Ramesh Gowda' : 'Smt. Sunitha R';

  String _categoryIcon(String category) => switch (category) {
    'Water' => '💧',
    'Road' => '🛣️',
    'Streetlight' => '💡',
    'Sanitation' => '🧹',
    _ => '📋',
  };

  String _pageStepLabel(int step, int total) =>
      _text('Step $step of $total', 'ಹಂತ $step / $total');

  Widget _progress(int step, int total) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          _pageStepLabel(step, total),
          style: Theme.of(context).textTheme.labelLarge,
        ),
        const SizedBox(height: 8),
        LinearProgressIndicator(value: step / total),
      ],
    );
  }

  Widget _demoNotice({String? message}) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: Theme.of(context).colorScheme.surfaceContainerHighest,
        border: Border(
          left: BorderSide(
            color: Theme.of(context).colorScheme.secondary,
            width: 4,
          ),
        ),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Icon(Icons.info_outline, size: 20),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              message ??
                  _text(
                    'Demo only. No information is sent to or saved on a server.',
                    'ಡೆಮೊ ಮಾತ್ರ. ಯಾವುದೇ ಮಾಹಿತಿ ಸರ್ವರ್‌ಗೆ ಕಳುಹಿಸುವುದಿಲ್ಲ ಅಥವಾ ಉಳಿಸುವುದಿಲ್ಲ.',
                  ),
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ),
        ],
      ),
    );
  }

  Widget _primaryButton({
    required String label,
    required VoidCallback? onPressed,
    IconData? icon,
  }) {
    return SizedBox(
      width: double.infinity,
      child: FilledButton.icon(
        onPressed: onPressed,
        icon: Icon(icon ?? Icons.arrow_forward),
        label: Text(label),
      ),
    );
  }

  Widget _languagePage() {
    return ListView(
      padding: const EdgeInsets.all(24),
      children: [
        const SizedBox(height: 48),
        Icon(
          Icons.account_balance,
          size: 64,
          color: Theme.of(context).colorScheme.primary,
        ),
        const SizedBox(height: 20),
        Text(
          'Gram Complaint',
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.headlineMedium
              ?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 8),
        Text(
          'ಗ್ರಾಮ ದೂರು',
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 12),
        Text(
          'Choose your language · ಭಾಷೆ ಆಯ್ಕೆಮಾಡಿ',
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.bodyMedium,
        ),
        const SizedBox(height: 32),
        _primaryButton(
          label: 'English',
          onPressed: () => _selectLanguage(false),
        ),
        const SizedBox(height: 12),
        OutlinedButton(
          onPressed: () => _selectLanguage(true),
          child: const Text('ಕನ್ನಡ'),
        ),
        const SizedBox(height: 24),
        _demoNotice(),
      ],
    );
  }

  Widget _aadhaarPage() {
    final canContinue = _aadhaarDigits.length == 12 && _consentGiven;
    return ListView(
      padding: const EdgeInsets.all(20),
      children: [
        _progress(2, 2),
        const SizedBox(height: 20),
        Text(
          _text('Create a citizen account', 'ನಾಗರಿಕ ಖಾತೆ ರಚಿಸಿ'),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 8),
        Text(
          _text(
            'This mobile number has not completed Aadhaar verification yet.',
            'ಈ ಮೊಬೈಲ್ ಸಂಖ್ಯೆಗೆ ಆಧಾರ್ ಪರಿಶೀಲನೆ ಇನ್ನೂ ಪೂರ್ಣಗೊಂಡಿಲ್ಲ.',
          ),
        ),
        const SizedBox(height: 16),
        Text(
          _text('Aadhaar number (demo only)', 'ಆಧಾರ್ ಸಂಖ್ಯೆ (ಡೆಮೊ ಮಾತ್ರ)'),
          style: Theme.of(context).textTheme.labelLarge,
        ),
        const SizedBox(height: 8),
        TextField(
          key: const ValueKey('aadhaar-input'),
          controller: _aadhaarController,
          keyboardType: TextInputType.number,
          inputFormatters: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(12),
          ],
          decoration: InputDecoration(
            hintText: 'XXXX XXXX XXXX',
            errorText: _aadhaarError,
            prefixIcon: const Icon(Icons.fingerprint),
          ),
          onChanged: (value) => setState(() {
            _aadhaarDigits = value;
            _aadhaarError = null;
          }),
        ),
        const SizedBox(height: 8),
        CheckboxListTile(
          key: const ValueKey('aadhaar-consent'),
          contentPadding: EdgeInsets.zero,
          controlAffinity: ListTileControlAffinity.leading,
          value: _consentGiven,
          onChanged: (value) => setState(() => _consentGiven = value ?? false),
          title: Text(
            _text(
              'I agree to the simulated identity verification.',
              'ಡೆಮೊ ಗುರುತು ಪರಿಶೀಲನೆಗೆ ನಾನು ಒಪ್ಪುತ್ತೇನೆ.',
            ),
          ),
        ),
        const SizedBox(height: 12),
        _demoNotice(
          message: _text(
            'Do not enter a real Aadhaar number. Use any made-up 12 digits. '
                'This demo does not store or send the value. OTP: 123456.',
            'ನಿಜವಾದ ಆಧಾರ್ ಸಂಖ್ಯೆಯನ್ನು ನಮೂದಿಸಬೇಡಿ. ಯಾವುದೇ ಕಾಲ್ಪನಿಕ 12 ಅಂಕಿಗಳನ್ನು ಬಳಸಿ. '
                'ಈ ಡೆಮೊ ಸಂಖ್ಯೆಯನ್ನು ಉಳಿಸುವುದಿಲ್ಲ ಅಥವಾ ಕಳುಹಿಸುವುದಿಲ್ಲ. ಒಟಿಪಿ: 123456.',
          ),
        ),
        const SizedBox(height: 16),
        _primaryButton(
          label: _text('Send OTP', 'ಒಟಿಪಿ ಕಳುಹಿಸಿ'),
          icon: Icons.sms_outlined,
          onPressed: canContinue ? _sendAadhaarOtp : null,
        ),
      ],
    );
  }

  Widget _otpPage({required bool forAadhaar}) {
    final controller = forAadhaar
        ? _aadhaarOtpController
        : _mobileOtpController;
    final title = forAadhaar
        ? _text('Verify Aadhaar OTP', 'ಆಧಾರ್ ಒಟಿಪಿ ಪರಿಶೀಲಿಸಿ')
        : _text('Verify mobile OTP', 'ಮೊಬೈಲ್ ಒಟಿಪಿ ಪರಿಶೀಲಿಸಿ');
    final recipient = forAadhaar
        ? _text(
            'A demo OTP was sent to the mobile linked to your ID.',
            'ನಿಮ್ಮ ಗುರುತಿಗೆ ಜೋಡಿಸಲಾದ ಮೊಬೈಲ್‌ಗೆ ಡೆಮೊ ಒಟಿಪಿ ಕಳುಹಿಸಲಾಗಿದೆ.',
          )
        : _text(
            'A demo SMS OTP was sent to +91 ${_mobileController.text}.',
            '+91 ${_mobileController.text} ಗೆ ಡೆಮೊ ಎಸ್‌ಎಂಎಸ್ ಒಟಿಪಿ ಕಳುಹಿಸಲಾಗಿದೆ.',
          );
    return ListView(
      padding: const EdgeInsets.all(20),
      children: [
        const SizedBox(height: 12),
        Text(title, style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 8),
        Text(recipient),
        const SizedBox(height: 20),
        TextField(
          key: ValueKey(forAadhaar ? 'aadhaar-otp' : 'mobile-otp'),
          controller: controller,
          keyboardType: TextInputType.number,
          textAlign: TextAlign.center,
          inputFormatters: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(6),
          ],
          decoration: InputDecoration(hintText: '······', errorText: _otpError),
        ),
        const SizedBox(height: 16),
        _demoNotice(
          message: _text(
            'Demo OTP: 123456. No SMS or identity service is contacted.',
            'ಡೆಮೊ ಒಟಿಪಿ: 123456. ಯಾವುದೇ ಎಸ್‌ಎಂಎಸ್ ಅಥವಾ ಗುರುತು ಸೇವೆಯನ್ನು ಸಂಪರ್ಕಿಸುವುದಿಲ್ಲ.',
          ),
        ),
        const SizedBox(height: 20),
        _primaryButton(
          label: _text('Verify OTP', 'ಒಟಿಪಿ ಪರಿಶೀಲಿಸಿ'),
          onPressed: () =>
              forAadhaar ? _verifyAadhaarOtp() : _verifyMobileOtp(),
          icon: Icons.verified_outlined,
        ),
      ],
    );
  }

  Widget _mobilePage() {
    return ListView(
      padding: const EdgeInsets.all(20),
      children: [
        _progress(1, 2),
        const SizedBox(height: 20),
        Text(
          _text(
            'Log in with your mobile number',
            'ಮೊಬೈಲ್ ಸಂಖ್ಯೆಯಿಂದ ಲಾಗಿನ್ ಮಾಡಿ',
          ),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 8),
        Text(
          _text(
            'We will check the number first. If Aadhaar was verified before, '
                'mobile OTP is enough. Otherwise, we will ask you to verify Aadhaar once.',
            'ಮೊದಲು ಸಂಖ್ಯೆಯನ್ನು ಪರಿಶೀಲಿಸುತ್ತೇವೆ. ಆಧಾರ್ ಈಗಾಗಲೇ ಪರಿಶೀಲಿಸಿದ್ದರೆ '
                'ಮೊಬೈಲ್ ಒಟಿಪಿ ಸಾಕು. ಇಲ್ಲದಿದ್ದರೆ ಒಮ್ಮೆ ಆಧಾರ್ ಪರಿಶೀಲಿಸಲು ಕೇಳುತ್ತೇವೆ.',
          ),
        ),
        const SizedBox(height: 12),
        TextField(
          key: const ValueKey('mobile-input'),
          controller: _mobileController,
          keyboardType: TextInputType.phone,
          inputFormatters: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(10),
          ],
          decoration: InputDecoration(
            prefixText: '+91  ',
            hintText: '98XXXXXXXX',
            prefixIcon: const Icon(Icons.phone_android),
          ),
          onChanged: (_) => setState(() {}),
        ),
        const SizedBox(height: 12),
        _demoNotice(
          message: _text(
            'Demo only. This number is not sent to an SMS gateway.',
            'ಡೆಮೊ ಮಾತ್ರ. ಈ ಸಂಖ್ಯೆಯನ್ನು ಎಸ್‌ಎಂಎಸ್ ಗೇಟ್‌ವೇಗೆ ಕಳುಹಿಸುವುದಿಲ್ಲ.',
          ),
        ),
        const SizedBox(height: 20),
        _primaryButton(
          label: _text(
            'Continue with mobile OTP',
            'ಮೊಬೈಲ್ ಒಟಿಪಿಯೊಂದಿಗೆ ಮುಂದುವರಿಸಿ',
          ),
          icon: Icons.sms_outlined,
          onPressed: _mobileController.text.length == 10
              ? _sendMobileOtp
              : null,
        ),
      ],
    );
  }

  Widget _homePage() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                _text('Namaskara!', 'ನಮಸ್ಕಾರ!'),
                style: Theme.of(context).textTheme.headlineSmall
                    ?.copyWith(fontWeight: FontWeight.w700),
              ),
            ),
            TextButton.icon(
              onPressed: _logOut,
              icon: const Icon(Icons.logout),
              label: Text(_text('Log out', 'ಲಾಗ್ ಔಟ್')),
            ),
          ],
        ),
        if (_returningCitizen) ...[
          const SizedBox(height: 8),
          _demoNotice(
            message: _text(
              'Aadhaar was already verified for this number in this demo session.',
              'ಈ ಡೆಮೊ ಸೆಷನ್‌ನಲ್ಲಿ ಈ ಸಂಖ್ಯೆಗೆ ಆಧಾರ್ ಈಗಾಗಲೇ ಪರಿಶೀಲಿಸಲಾಗಿದೆ.',
            ),
          ),
        ],
        const SizedBox(height: 4),
        Text(
          _text('Your complaints and updates', 'ನಿಮ್ಮ ದೂರುಗಳು ಮತ್ತು ನವೀಕರಣಗಳು'),
          style: Theme.of(context).textTheme.bodyMedium,
        ),
        const SizedBox(height: 16),
        _demoNotice(),
        const SizedBox(height: 16),
        _primaryButton(
          label: _text('New complaint', 'ಹೊಸ ದೂರು'),
          icon: Icons.add,
          onPressed: _startComplaint,
        ),
        const SizedBox(height: 20),
        Text(
          _text('Recent complaints', 'ಇತ್ತೀಚಿನ ದೂರುಗಳು'),
          style: Theme.of(context).textTheme.titleMedium,
        ),
        const SizedBox(height: 8),
        for (final complaint in _complaints) _complaintCard(complaint),
      ],
    );
  }

  Widget _complaintCard(_DemoComplaint complaint) {
    final color = _statusColor(complaint.status, context);
    return Card(
      margin: const EdgeInsets.only(bottom: 10),
      child: InkWell(
        borderRadius: BorderRadius.circular(14),
        onTap: () => _openComplaint(complaint),
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Text(
                    '${_categoryIcon(complaint.category)} ${complaint.id}',
                    style: Theme.of(context).textTheme.titleSmall,
                  ),
                  const Spacer(),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 4,
                    ),
                    decoration: BoxDecoration(
                      color: color.withValues(alpha: 0.14),
                      borderRadius: BorderRadius.circular(20),
                    ),
                    child: Text(
                      _statusName(complaint.status),
                      style: TextStyle(
                        color: color,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Text(
                complaint.description,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
              ),
              const SizedBox(height: 6),
              Text(
                '${complaint.gramPanchayat}, ${complaint.taluk} · '
                '${_formatDate(complaint.createdAt)}',
                style: Theme.of(context).textTheme.bodySmall,
              ),
              if (complaint.voiceSeconds != null)
                Padding(
                  padding: const EdgeInsets.only(top: 6),
                  child: Text(
                    '🎙 ${_text('Voice note', 'ಧ್ವನಿ ಸಂದೇಶ')} · '
                    '${complaint.voiceSeconds}s',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _categoryPage() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          _text('What is the problem?', 'ಸಮಸ್ಯೆ ಏನು?'),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 6),
        Text(
          _text('Choose a complaint category.', 'ದೂರು ವರ್ಗವನ್ನು ಆಯ್ಕೆಮಾಡಿ.'),
        ),
        const SizedBox(height: 16),
        GridView.count(
          crossAxisCount: 2,
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          crossAxisSpacing: 12,
          mainAxisSpacing: 12,
          childAspectRatio: 1.15,
          children: [
            for (final entry in _categories.entries)
              Card(
                child: InkWell(
                  borderRadius: BorderRadius.circular(14),
                  onTap: () => setState(() {
                    _category = entry.key;
                    _page = _CitizenPage.location;
                  }),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      Icon(
                        entry.value,
                        size: 38,
                        color: Theme.of(context).colorScheme.primary,
                      ),
                      const SizedBox(height: 10),
                      Text(
                        _categoryName(entry.key),
                        textAlign: TextAlign.center,
                        style: Theme.of(context).textTheme.titleSmall,
                      ),
                    ],
                  ),
                ),
              ),
          ],
        ),
      ],
    );
  }

  Widget _locationPage() {
    final gps = _taluk == null ? const <String>[] : _areas[_taluk]!;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        _progress(1, 3),
        const SizedBox(height: 16),
        Text(
          _text('Where is the issue?', 'ಸಮಸ್ಯೆ ಎಲ್ಲಿದೆ?'),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '${_categoryIcon(_category)} ${_categoryName(_category)}',
                  style: Theme.of(context).textTheme.titleMedium,
                ),
                const SizedBox(height: 14),
                Text(
                  _text('Taluka', 'ತಾಲ್ಲೂಕು'),
                  style: Theme.of(context).textTheme.labelLarge,
                ),
                const SizedBox(height: 6),
                DropdownButtonFormField<String>(
                  key: const ValueKey('taluk-dropdown'),
                  initialValue: _taluk,
                  decoration: InputDecoration(
                    hintText: _text('Select taluka', 'ತಾಲ್ಲೂಕು ಆಯ್ಕೆಮಾಡಿ'),
                    prefixIcon: const Icon(Icons.map_outlined),
                  ),
                  items: _areas.keys
                      .map(
                        (area) =>
                            DropdownMenuItem(value: area, child: Text(area)),
                      )
                      .toList(),
                  onChanged: (value) => setState(() {
                    _taluk = value;
                    _gramPanchayat = null;
                  }),
                ),
                const SizedBox(height: 14),
                Text(
                  _text('Gram Panchayat', 'ಗ್ರಾಮ ಪಂಚಾಯತ್'),
                  style: Theme.of(context).textTheme.labelLarge,
                ),
                const SizedBox(height: 6),
                DropdownButtonFormField<String>(
                  key: ValueKey('gp-dropdown-${_taluk ?? 'none'}'),
                  initialValue: _gramPanchayat,
                  decoration: InputDecoration(
                    hintText: _text(
                      'Select Gram Panchayat',
                      'ಗ್ರಾಮ ಪಂಚಾಯತ್ ಆಯ್ಕೆಮಾಡಿ',
                    ),
                    prefixIcon: const Icon(Icons.location_city_outlined),
                  ),
                  items: gps
                      .map((gp) => DropdownMenuItem(value: gp, child: Text(gp)))
                      .toList(),
                  onChanged: _taluk == null
                      ? null
                      : (value) => setState(() => _gramPanchayat = value),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 8),
        _demoNotice(
          message: _text(
            'Demo location only. No GPS is accessed.',
            'ಡೆಮೊ ಸ್ಥಳ ಮಾತ್ರ. ಜಿಪಿಎಸ್ ಬಳಸುವುದಿಲ್ಲ.',
          ),
        ),
        const SizedBox(height: 16),
        _primaryButton(
          label: _text('Continue', 'ಮುಂದುವರಿಸಿ'),
          onPressed: _gramPanchayat == null
              ? null
              : () => setState(() => _page = _CitizenPage.evidence),
        ),
      ],
    );
  }

  Widget _evidencePage() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        _progress(2, 3),
        const SizedBox(height: 16),
        Text(
          _text('Add evidence (optional)', 'ಸಾಕ್ಷ್ಯ ಸೇರಿಸಿ (ಐಚ್ಛಿಕ)'),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 6),
        Text(
          '${_gramPanchayat ?? ''}, ${_taluk ?? ''}',
          style: Theme.of(context).textTheme.bodyMedium,
        ),
        const SizedBox(height: 12),
        if (_photoCaptured)
          Container(
            height: 128,
            decoration: BoxDecoration(
              color: Theme.of(context).colorScheme.surfaceContainerHighest,
              borderRadius: BorderRadius.circular(14),
              border: Border.all(color: Theme.of(context).colorScheme.outline),
            ),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Icon(
                  _categories[_category],
                  size: 42,
                  color: Theme.of(context).colorScheme.primary,
                ),
                const SizedBox(height: 8),
                Text(_text('Demo photo captured', 'ಡೆಮೊ ಫೋಟೋ ತೆಗೆದಿದೆ')),
                Text(
                  '📍 ${_formatDate(_photoCapturedAt!)}',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
          ),
        OutlinedButton.icon(
          onPressed: () => setState(() {
            _photoCaptured = true;
            _photoCapturedAt = DateTime.now();
          }),
          icon: Icon(_photoCaptured ? Icons.replay : Icons.camera_alt_outlined),
          label: Text(
            _photoCaptured
                ? _text('Retake demo photo', 'ಡೆಮೊ ಫೋಟೋ ಮತ್ತೆ ತೆಗೆಯಿರಿ')
                : _text(
                    'Simulate photo capture',
                    'ಫೋಟೋ ತೆಗೆಯುವುದನ್ನು ಅನುಕರಿಸಿ',
                  ),
          ),
        ),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Row(
              children: [
                IconButton.filled(
                  tooltip: _isRecording
                      ? _text('Stop recording', 'ರೆಕಾರ್ಡಿಂಗ್ ನಿಲ್ಲಿಸಿ')
                      : _text('Start recording', 'ರೆಕಾರ್ಡಿಂಗ್ ಪ್ರಾರಂಭಿಸಿ'),
                  onPressed: _toggleRecording,
                  style: IconButton.styleFrom(
                    backgroundColor: Theme.of(context).colorScheme.error,
                    foregroundColor: Theme.of(context).colorScheme.onError,
                    fixedSize: const Size(56, 56),
                  ),
                  icon: Icon(_isRecording ? Icons.stop : Icons.mic),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        _isRecording
                            ? _text('Recording demo…', 'ಡೆಮೊ ರೆಕಾರ್ಡಿಂಗ್…')
                            : _voiceSeconds != null
                            ? _text('Voice note ready', 'ಧ್ವನಿ ಸಂದೇಶ ಸಿದ್ಧ')
                            : _text(
                                'Record a voice note (up to 60 sec)',
                                'ಧ್ವನಿ ಸಂದೇಶ ರೆಕಾರ್ಡ್ ಮಾಡಿ (60 ಸೆಕೆಂಡ್)',
                              ),
                        style: Theme.of(context).textTheme.titleSmall,
                      ),
                      const SizedBox(height: 4),
                      Text(
                        _isRecording
                            ? '0:${_remainingSeconds.toString().padLeft(2, '0')} left'
                            : _voiceSeconds == null
                            ? _text(
                                'Tap the microphone to start',
                                'ಪ್ರಾರಂಭಿಸಲು ಮೈಕ್ರೋಫೋನ್ ಒತ್ತಿ',
                              )
                            : '0:${_voiceSeconds.toString().padLeft(2, '0')}',
                        style: Theme.of(context).textTheme.bodySmall,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        _demoNotice(
          message: _text(
            'This is a UI simulation. No photo or audio is actually captured.',
            'ಇದು UI ಡೆಮೊ. ಫೋಟೋ ಅಥವಾ ಧ್ವನಿಯನ್ನು ನಿಜವಾಗಿ ಸೆರೆಹಿಡಿಯುವುದಿಲ್ಲ.',
          ),
        ),
        const SizedBox(height: 12),
        _primaryButton(
          label: _text('Continue', 'ಮುಂದುವರಿಸಿ'),
          onPressed: _isRecording
              ? null
              : () => setState(() => _page = _CitizenPage.description),
        ),
      ],
    );
  }

  Widget _descriptionPage() {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        _progress(3, 3),
        const SizedBox(height: 16),
        Text(
          _text('Describe the problem', 'ಸಮಸ್ಯೆಯನ್ನು ವಿವರಿಸಿ'),
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 6),
        Text(
          _text('Optional · up to 200 characters', 'ಐಚ್ಛಿಕ · 200 ಅಕ್ಷರಗಳವರೆಗೆ'),
        ),
        const SizedBox(height: 12),
        TextField(
          key: const ValueKey('complaint-description'),
          controller: _descriptionController,
          maxLength: 200,
          maxLengthEnforcement: MaxLengthEnforcement.enforced,
          maxLines: 5,
          textCapitalization: TextCapitalization.sentences,
          decoration: InputDecoration(
            hintText: _text('Tell us what happened…', 'ಏನಾಯಿತು ಎಂದು ವಿವರಿಸಿ…'),
            alignLabelWithHint: true,
          ),
        ),
        TextButton.icon(
          onPressed: () => _descriptionController.text = 'ನಮ್ಮ ಗ್ರಾಮದ ಮುಖ್ಯ ರಸ್ತೆಯಲ್ಲಿ ದೊಡ್ಡ ಗುಂಡಿ ಬಿದ್ದಿದೆ, ಮಳೆಯಲ್ಲಿ ಅಪಘಾತದ ಅಪಾಯವಿದೆ. ದಯವಿಟ್ಟು ಸರಿಪಡಿಸಿ.',
          icon: const Icon(Icons.text_snippet_outlined),
          label: Text(
            _text('Insert sample Kannada text', 'ಮಾದರಿ ಕನ್ನಡ ಪಠ್ಯ ಸೇರಿಸಿ'),
          ),
        ),
        const SizedBox(height: 8),
        _demoNotice(),
        const SizedBox(height: 12),
        _primaryButton(
          label: _text('Submit complaint', 'ದೂರು ಸಲ್ಲಿಸಿ'),
          icon: Icons.send_outlined,
          onPressed: _submitComplaint,
        ),
      ],
    );
  }

  Widget _submittedPage() {
    final complaint = _selectedComplaint;
    if (complaint == null) return _homePage();
    return ListView(
      padding: const EdgeInsets.all(20),
      children: [
        const SizedBox(height: 8),
        Icon(Icons.check_circle, size: 64, color: const Color(0xFF2E8B57)),
        const SizedBox(height: 12),
        Text(
          _text('Complaint submitted', 'ದೂರು ಸಲ್ಲಿಸಲಾಗಿದೆ'),
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 8),
        Text(
          complaint.id,
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.headlineSmall?.copyWith(
            color: Theme.of(context).colorScheme.primary,
            fontWeight: FontWeight.w700,
          ),
        ),
        Text(
          _formatDate(complaint.createdAt),
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.bodySmall,
        ),
        const SizedBox(height: 16),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  _text('Demo routing', 'ಡೆಮೊ ಹಂಚಿಕೆ'),
                  style: Theme.of(context).textTheme.titleMedium,
                ),
                const SizedBox(height: 10),
                _routeLine(
                  Icons.assignment_ind_outlined,
                  _text('Sent to PDO', 'ಪಿಡಿಒಗೆ ಕಳುಹಿಸಲಾಗಿದೆ'),
                  '${_pdoFor(complaint.gramPanchayat)} · ${complaint.gramPanchayat}',
                ),
                const SizedBox(height: 8),
                _routeLine(
                  Icons.visibility_outlined,
                  _text('Copy to EO', 'ಇಒಗೆ ಪ್ರತಿ'),
                  _eoFor(complaint.taluk),
                ),
                const SizedBox(height: 8),
                _routeLine(
                  Icons.account_balance_outlined,
                  _text('Copy to CEO', 'ಸಿಇಒಗೆ ಪ್ರತಿ'),
                  'Smt. Anitha K · Ramanagara ZP',
                ),
              ],
            ),
          ),
        ),
        _demoNotice(),
        const SizedBox(height: 16),
        _primaryButton(
          label: _text('Track complaint', 'ದೂರನ್ನು ಟ್ರ್ಯಾಕ್ ಮಾಡಿ'),
          icon: Icons.timeline,
          onPressed: () => setState(() => _page = _CitizenPage.tracking),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: () => setState(() => _page = _CitizenPage.home),
          icon: const Icon(Icons.home_outlined),
          label: Text(_text('My complaints', 'ನನ್ನ ದೂರುಗಳು')),
        ),
      ],
    );
  }

  Widget _routeLine(IconData icon, String title, String detail) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, size: 20, color: Theme.of(context).colorScheme.primary),
        const SizedBox(width: 8),
        Expanded(
          child: Text.rich(
            TextSpan(
              children: [
                TextSpan(
                  text: '$title: ',
                  style: const TextStyle(fontWeight: FontWeight.w600),
                ),
                TextSpan(text: detail),
              ],
            ),
          ),
        ),
      ],
    );
  }

  Widget _trackingPage() {
    final complaint = _selectedComplaint;
    if (complaint == null) return _homePage();
    final color = _statusColor(complaint.status, context);
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        '${_categoryIcon(complaint.category)} '
                        '${_categoryName(complaint.category)}',
                        style: Theme.of(context).textTheme.titleMedium,
                      ),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 4,
                      ),
                      decoration: BoxDecoration(
                        color: color.withValues(alpha: 0.14),
                        borderRadius: BorderRadius.circular(20),
                      ),
                      child: Text(
                        _statusName(complaint.status),
                        style: TextStyle(
                          color: color,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Text(complaint.id),
                const SizedBox(height: 4),
                Text('${complaint.gramPanchayat}, ${complaint.taluk}'),
                const Divider(height: 24),
                Text(complaint.description),
              ],
            ),
          ),
        ),
        if (complaint.photoCapturedAt != null)
          Card(
            child: ListTile(
              leading: const Icon(Icons.camera_alt_outlined),
              title: Text(_text('Demo photo evidence', 'ಡೆಮೊ ಫೋಟೋ ಸಾಕ್ಷ್ಯ')),
              subtitle: Text(_formatDate(complaint.photoCapturedAt!)),
            ),
          ),
        if (complaint.voiceSeconds != null)
          Card(
            child: ListTile(
              leading: const Icon(Icons.mic_none),
              title: Text(_text('Demo voice note', 'ಡೆಮೊ ಧ್ವನಿ ಸಂದೇಶ')),
              subtitle: Text(
                '0:${complaint.voiceSeconds.toString().padLeft(2, '0')}',
              ),
            ),
          ),
        Text(
          _text('Timeline', 'ಸಮಯರೇಖೆ'),
          style: Theme.of(context).textTheme.titleMedium,
        ),
        const SizedBox(height: 8),
        for (final event in complaint.history)
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: Icon(
              Icons.circle,
              size: 12,
              color: Theme.of(context).colorScheme.primary,
            ),
            title: Text(_eventName(event.kind)),
            subtitle: Text(_formatDate(event.time)),
          ),
        if (complaint.status == _DemoStatus.resolved) ...[
          const SizedBox(height: 8),
          Text(
            _text('Is the problem fixed?', 'ಸಮಸ್ಯೆ ಪರಿಹಾರವಾಗಿದೆಯೇ?'),
            style: Theme.of(context).textTheme.titleSmall,
          ),
          const SizedBox(height: 8),
          _primaryButton(
            label: _text('Yes, fixed', 'ಹೌದು, ಪರಿಹಾರವಾಗಿದೆ'),
            icon: Icons.thumb_up_alt_outlined,
            onPressed: () => _updateComplaintStatus(_DemoStatus.confirmed),
          ),
          const SizedBox(height: 8),
          OutlinedButton.icon(
            onPressed: () => _updateComplaintStatus(_DemoStatus.reopened),
            icon: const Icon(Icons.refresh),
            label: Text(_text('No, reopen', 'ಇಲ್ಲ, ಮರುತೆರೆಯಿರಿ')),
          ),
        ],
        _demoNotice(),
      ],
    );
  }

  Widget _pageBody() {
    return switch (_page) {
      _CitizenPage.language => _languagePage(),
      _CitizenPage.aadhaar => _aadhaarPage(),
      _CitizenPage.aadhaarOtp => _otpPage(forAadhaar: true),
      _CitizenPage.mobile => _mobilePage(),
      _CitizenPage.mobileOtp => _otpPage(forAadhaar: false),
      _CitizenPage.home => _homePage(),
      _CitizenPage.categories => _categoryPage(),
      _CitizenPage.location => _locationPage(),
      _CitizenPage.evidence => _evidencePage(),
      _CitizenPage.description => _descriptionPage(),
      _CitizenPage.submitted => _submittedPage(),
      _CitizenPage.tracking => _trackingPage(),
    };
  }

  @override
  Widget build(BuildContext context) {
    final atRoot = _page == _CitizenPage.language || _page == _CitizenPage.home;
    return Scaffold(
      appBar: AppBar(
        leading: IconButton(
          tooltip: atRoot ? _text('Close', 'ಮುಚ್ಚಿ') : _text('Back', 'ಹಿಂದೆ'),
          onPressed: _goBack,
          icon: Icon(atRoot ? Icons.close : Icons.arrow_back),
        ),
        title: Text(_pageTitle),
        actions: [
          if (_page != _CitizenPage.language)
            TextButton(
              onPressed: () => setState(() => _isKannada = !_isKannada),
              child: Text(
                _isKannada ? 'English' : 'ಕನ್ನಡ',
                style: TextStyle(
                  color: Theme.of(context).colorScheme.onPrimary,
                ),
              ),
            ),
        ],
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(4),
          child: ColoredBox(
            color: Theme.of(context).colorScheme.secondary,
            child: const SizedBox(height: 4, width: double.infinity),
          ),
        ),
      ),
      body: SafeArea(top: false, child: _pageBody()),
    );
  }
}
