import 'package:flutter/material.dart';

import '../../core/bridge/native_bridge.dart';
import '../../core/storage/local_prefs.dart';
import '../../core/theme/unloop_palette.dart';

class PermissionsWizardScreen extends StatefulWidget {
  const PermissionsWizardScreen({super.key, required this.prefs});

  final LocalPrefs prefs;

  @override
  State<PermissionsWizardScreen> createState() =>
      _PermissionsWizardScreenState();
}

class _PermissionsWizardScreenState extends State<PermissionsWizardScreen>
    with WidgetsBindingObserver {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    widget.prefs.refreshPermissions();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      widget.prefs.refreshPermissions();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: widget.prefs,
      builder: (context, _) {
        final p = widget.prefs.permissions;
        final steps = [
          _PermissionStep(
            stepNumber: 1,
            title: 'Accessibility Service',
            description:
                'Detects Reels, Shorts, Spotlight, and browser URLs locally on-device — allows DM Reels while blocking infinite swiping.',
            granted: p.accessibility,
            requiredStep: true,
            onAction: NativeBridge.openAccessibilitySettings,
          ),
          _PermissionStep(
            stepNumber: 2,
            title: 'Display Over Other Apps',
            description:
                'Powers the 3-second Intentionality pause, 80% visual dimmer, and Cooldown replacement screen.',
            granted: p.overlay,
            requiredStep: true,
            onAction: () => NativeBridge.openPermissionSettings('overlay'),
          ),
          _PermissionStep(
            stepNumber: 3,
            title: 'Usage Access',
            description:
                'Reads daily app foreground minutes to calculate your 0–100 Focus Score.',
            granted: p.usageStats,
            requiredStep: true,
            onAction: () => NativeBridge.openPermissionSettings('usageStats'),
          ),
          _PermissionStep(
            stepNumber: 4,
            title: 'Unrestricted Battery Optimization',
            description:
                'Prevents Android OEMs from killing Unloop’s AccessibilityService in the background.',
            granted: p.batteryOptimization,
            requiredStep: false,
            onAction: () =>
                NativeBridge.openPermissionSettings('batteryOptimization'),
          ),
        ];

        return Scaffold(
          appBar: AppBar(
            title: const Text('Permissions Checklist'),
            actions: [
              IconButton(
                onPressed: widget.prefs.refreshPermissions,
                icon: const Icon(Icons.refresh_rounded),
                tooltip: 'Refresh status',
              ),
            ],
          ),
          body: ListView(
            padding: const EdgeInsets.fromLTRB(20, 8, 20, 32),
            children: [
              const Text(
                'Grant these Android permissions so Unloop can detect short-video loops and protect your focus locally.',
                style: TextStyle(fontSize: 13.5, color: UnloopPalette.muted),
              ),
              const SizedBox(height: 16),
              for (final step in steps) ...[
                _PermissionCard(step: step),
                const SizedBox(height: 12),
              ],
              const SizedBox(height: 8),
              FilledButton(
                onPressed: () => Navigator.of(context).pop(),
                style: FilledButton.styleFrom(
                  backgroundColor: UnloopPalette.ink,
                  foregroundColor: Colors.white,
                  padding: const EdgeInsets.symmetric(vertical: 16),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(16),
                  ),
                ),
                child: Text(
                  p.allCoreGranted
                      ? 'All Core Permissions Ready — Return'
                      : 'Back to Unloop',
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}

class _PermissionStep {
  const _PermissionStep({
    required this.stepNumber,
    required this.title,
    required this.description,
    required this.granted,
    required this.requiredStep,
    required this.onAction,
  });

  final int stepNumber;
  final String title;
  final String description;
  final bool granted;
  final bool requiredStep;
  final VoidCallback onAction;
}

class _PermissionCard extends StatelessWidget {
  const _PermissionCard({required this.step});

  final _PermissionStep step;

  @override
  Widget build(BuildContext context) {
    final badgeBg = step.granted
        ? UnloopPalette.mossTint
        : step.requiredStep
            ? UnloopPalette.amberTint
            : UnloopPalette.canvasWarm;
    final badgeFg = step.granted
        ? const Color(0xFF0F766E)
        : step.requiredStep
            ? const Color(0xFFB45309)
            : UnloopPalette.muted;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                CircleAvatar(
                  radius: 14,
                  backgroundColor: badgeBg,
                  child: step.granted
                      ? Icon(Icons.check_rounded, size: 16, color: badgeFg)
                      : Text(
                          '${step.stepNumber}',
                          style: TextStyle(
                            fontSize: 13,
                            fontWeight: FontWeight.w800,
                            color: badgeFg,
                            fontFeatures: UnloopPalette.tabularDigits,
                          ),
                        ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    step.title,
                    style: const TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.w700,
                      color: UnloopPalette.ink,
                    ),
                  ),
                ),
                Container(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                  decoration: BoxDecoration(
                    color: badgeBg,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    step.granted
                        ? 'READY'
                        : step.requiredStep
                            ? 'REQUIRED'
                            : 'OPTIONAL',
                    style: TextStyle(
                      fontSize: 11,
                      fontWeight: FontWeight.w800,
                      color: badgeFg,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Text(
              step.description,
              style: const TextStyle(fontSize: 13, color: UnloopPalette.muted),
            ),
            if (!step.granted) ...[
              const SizedBox(height: 12),
              Align(
                alignment: Alignment.centerRight,
                child: FilledButton(
                  onPressed: step.onAction,
                  style: FilledButton.styleFrom(
                    backgroundColor: UnloopPalette.ink,
                    foregroundColor: Colors.white,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(12),
                    ),
                  ),
                  child: const Text('Open Settings'),
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
