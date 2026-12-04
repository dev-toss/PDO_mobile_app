import 'package:flutter/material.dart';

import '../app_config.dart';
import 'agent_portal_screen.dart';

class HomeScreen extends StatelessWidget {
  const HomeScreen({super.key});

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
                  foregroundColor: theme.colorScheme.primary,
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
        title: const Text('Gram Complaint App'),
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
            const SizedBox(height: 12),
            Icon(
              Icons.account_balance,
              size: 56,
              color: Theme.of(context).colorScheme.primary,
            ),
            const SizedBox(height: 12),
            Text(
              'Karnataka PDO CRM',
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                fontWeight: FontWeight.w700,
                color: Theme.of(context).colorScheme.primary,
              ),
            ),
            const SizedBox(height: 4),
            const Text(
              'ಗ್ರಾಮ ದೂರು',
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 18),
            ),
            const SizedBox(height: 22),
            _accessCard(
              context: context,
              icon: Icons.person_outline,
              title: 'Citizen services',
              description:
                  'Create a complaint, add demo evidence, and track its '
                  'progress in English or Kannada.',
              buttonText: 'Start citizen demo',
              buttonKey: const ValueKey('open-citizen'),
              onPressed: () => Navigator.of(context).pushNamed('/citizen'),
            ),
            const SizedBox(height: 12),
            _accessCard(
              context: context,
              icon: Icons.assignment_ind_outlined,
              title: 'Agent portal',
              description:
                  'Create agent complaints and review complaint history.',
              buttonText: 'Open agent portal',
              outlined: true,
              onPressed: () {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => const AgentPortalScreen(),
                  ),
                );
              },
            ),
            const SizedBox(height: 12),
            _accessCard(
              context: context,
              icon: Icons.dashboard_outlined,
              title: 'Agent dashboard',
              description:
                  'Open the agent dashboard inside the app.',
              buttonText: 'Open agent dashboard',
              outlined: true,
              onPressed: () {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => AgentPortalScreen(
                      uri: AppConfig.agentDashboardUri,
                    ),
                  ),
                );
              },
            ),
            const SizedBox(height: 12),
            _accessCard(
              context: context,
              icon: Icons.account_balance_outlined,
              title: 'Nodal Officer dashboard',
              description:
                  'Open the Nodal Officer dashboard inside the app.',
              buttonText: 'Open Nodal Officer dashboard',
              outlined: true,
              onPressed: () {
                Navigator.of(context).push(
                  MaterialPageRoute<void>(
                    builder: (_) => AgentPortalScreen(
                      uri: AppConfig.nodalDashboardUri,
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
                    builder: (_) => AgentPortalScreen(
                      uri: AppConfig.ceoDashboardUri,
                    ),
                  ),
                );
              },
            ),
            const SizedBox(height: 8),
            Text(
              'Citizen screens are a local UI demo. Aadhaar, OTP, location, '
              'photos, audio, and complaint submission do not use live services.',
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
        ),
      ),
    );
  }
}
