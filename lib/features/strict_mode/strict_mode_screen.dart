import 'dart:async';
import 'package:flutter/material.dart';

import '../../core/bridge/native_bridge.dart';
import '../../core/storage/local_prefs.dart';
import '../../core/theme/unloop_palette.dart';

class StrictModeScreen extends StatefulWidget {
  const StrictModeScreen({super.key, required this.prefs});

  final LocalPrefs prefs;

  @override
  State<StrictModeScreen> createState() => _StrictModeScreenState();
}

class _StrictModeScreenState extends State<StrictModeScreen> {
  final TextEditingController _phraseController = TextEditingController();
  Timer? _countdownTimer;

  @override
  void initState() {
    super.initState();
    _countdownTimer = Timer.periodic(const Duration(seconds: 1), (_) {
      final unlock = widget.prefs.strictUnlockStatus;
      if (unlock.isUnlocked || unlock.pendingRemainingSeconds > 0) {
        widget.prefs.refreshStrictStatus();
      }
    });
  }

  @override
  void dispose() {
    _countdownTimer?.cancel();
    _phraseController.dispose();
    super.dispose();
  }

  LocalPrefs get prefs => widget.prefs;

  @override
  Widget build(BuildContext context) {
    final config = prefs.config;
    final unlock = prefs.strictUnlockStatus;
    final permissions = prefs.permissions;
    final deviceAdminActive = permissions.deviceAdmin;
    final locked = config.strictModeEnabled && !unlock.isUnlocked;

    return ListView(
      padding: const EdgeInsets.fromLTRB(20, 14, 20, 32),
      children: [
        Row(
          children: [
            const Expanded(
              child: Text(
                'Strict Mode',
                style: TextStyle(
                  fontSize: 26,
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.5,
                  color: UnloopPalette.ink,
                ),
              ),
            ),
            CircleAvatar(
              radius: 17,
              backgroundColor:
                  locked ? UnloopPalette.coralTint : UnloopPalette.mossTint,
              child: Icon(
                locked ? Icons.lock_rounded : Icons.lock_open_rounded,
                size: 18,
                color: locked ? UnloopPalette.coral : const Color(0xFF0F766E),
              ),
            ),
          ],
        ),
        const SizedBox(height: 16),

        // Editorial Strict Mode Status Banner
        AnimatedContainer(
          duration: const Duration(milliseconds: 260),
          padding: const EdgeInsets.all(18),
          decoration: BoxDecoration(
            color: locked
                ? UnloopPalette.cardBlush
                : config.strictModeEnabled
                    ? UnloopPalette.mossTint
                    : UnloopPalette.card,
            borderRadius: BorderRadius.circular(22),
            border: Border.all(
              color: locked
                  ? UnloopPalette.coral.withValues(alpha: 0.32)
                  : config.strictModeEnabled
                      ? UnloopPalette.moss.withValues(alpha: 0.35)
                      : UnloopPalette.border,
            ),
          ),
          child: Column(
            children: [
              Icon(
                locked
                    ? Icons.lock_rounded
                    : config.strictModeEnabled
                        ? Icons.lock_open_rounded
                        : Icons.shield_outlined,
                size: 28,
                color: locked
                    ? UnloopPalette.ink
                    : config.strictModeEnabled
                        ? const Color(0xFF0F766E)
                        : UnloopPalette.muted,
              ),
              const SizedBox(height: 8),
              Text(
                locked
                    ? 'STRICT MODE: LOCKED'
                    : config.strictModeEnabled
                        ? 'UNLOCKED (${_formatSeconds(unlock.unlockRemainingSeconds)})'
                        : 'STRICT MODE: OFF',
                style: const TextStyle(
                  fontSize: 14,
                  fontWeight: FontWeight.w800,
                  letterSpacing: 0.6,
                  color: UnloopPalette.ink,
                  fontFeatures: UnloopPalette.tabularDigits,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                locked
                    ? '5-min unlock requires 50-character phrase, waiting timer, or Partner PIN'
                    : config.strictModeEnabled
                        ? 'Temporary editing window open — tighten or adjust limits now'
                        : 'Prevent impulsive cap increases or disabling feeds',
                textAlign: TextAlign.center,
                style: const TextStyle(
                  fontSize: 12,
                  color: UnloopPalette.muted,
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),

        // Toggle + Cooldown Duration Card
        Card(
          child: Column(
            children: [
              SwitchListTile(
                secondary: Icon(
                  locked ? Icons.lock_rounded : Icons.verified_user_outlined,
                  color: locked ? UnloopPalette.coral : UnloopPalette.moss,
                ),
                title: const Text(
                  'Enable Strict Mode',
                  style: TextStyle(fontWeight: FontWeight.w700),
                ),
                subtitle: const Text(
                  'Locks cap loosening, feed disables, and schedule edits',
                  style: TextStyle(fontSize: 12, color: UnloopPalette.muted),
                ),
                value: config.strictModeEnabled,
                onChanged: (value) async {
                  final ok = await prefs.updateConfig({
                    'strictModeEnabled': value,
                  });
                  if (!ok && context.mounted) {
                    _showSnack(
                      context,
                      'Complete an unlock challenge below before disabling Strict Mode.',
                    );
                  }
                },
              ),
              const Divider(height: 1, indent: 16, endIndent: 16),
              Padding(
                padding: const EdgeInsets.fromLTRB(18, 14, 18, 16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Expanded(
                          child: Text(
                            'Settings Cooldown Delay',
                            style: TextStyle(
                              fontWeight: FontWeight.w700,
                              color: UnloopPalette.ink,
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        Text(
                          _formatMinutes(config.strictCooldownMinutes),
                          style: const TextStyle(
                            fontWeight: FontWeight.w800,
                            color: UnloopPalette.coral,
                            fontFeatures: UnloopPalette.tabularDigits,
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 8,
                      children: [
                        for (final mins in const [15, 60, 360, 1440])
                          ChoiceChip(
                            label: Text(_formatMinutes(mins)),
                            selected: config.strictCooldownMinutes == mins,
                            onSelected: (_) async {
                              final ok = await prefs.updateConfig({
                                'strictCooldownMinutes': mins,
                              });
                              if (!ok && context.mounted) {
                                _showSnack(
                                  context,
                                  'Strict Mode is locked — cannot shorten cooldown.',
                                );
                              }
                            },
                          ),
                      ],
                    ),
                    Slider(
                      value: config.strictCooldownMinutes
                          .clamp(15, 1440)
                          .toDouble(),
                      min: 15,
                      max: 1440,
                      divisions: 95,
                      label: _formatMinutes(config.strictCooldownMinutes),
                      onChanged: (v) async {
                        final ok = await prefs.updateConfig({
                          'strictCooldownMinutes': v.round(),
                        });
                        if (!ok && context.mounted) {
                          _showSnack(
                            context,
                            'Strict Mode is locked — cannot shorten cooldown.',
                          );
                        }
                      },
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),

        // Unlock Challenge Section when Locked
        AnimatedSize(
          duration: const Duration(milliseconds: 260),
          curve: Curves.easeOutCubic,
          child: locked
              ? Padding(
                  padding: const EdgeInsets.only(top: 14),
                  child: Card(
                    child: Padding(
                      padding: const EdgeInsets.all(18),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Unlock Strict Settings (5-Min Window)',
                            style: TextStyle(
                              fontSize: 15,
                              fontWeight: FontWeight.w800,
                              color: UnloopPalette.ink,
                            ),
                          ),
                          const SizedBox(height: 6),
                          if (config.hasPartnerPin) ...[
                            const Text(
                              'An Accountability Partner PIN is set. Enter the Partner PIN to unlock settings.',
                              style: TextStyle(
                                fontSize: 12.5,
                                color: UnloopPalette.muted,
                              ),
                            ),
                            const SizedBox(height: 12),
                            SizedBox(
                              width: double.infinity,
                              child: FilledButton.icon(
                                onPressed: () => _showVerifyPinDialog(context),
                                style: FilledButton.styleFrom(
                                  backgroundColor: UnloopPalette.ink,
                                  foregroundColor: Colors.white,
                                ),
                                icon: const Icon(Icons.pin_rounded),
                                label: const Text('Enter Partner PIN'),
                              ),
                            ),
                          ] else ...[
                            Container(
                              width: double.infinity,
                              padding: const EdgeInsets.all(12),
                              decoration: BoxDecoration(
                                color: UnloopPalette.canvas,
                                borderRadius: BorderRadius.circular(14),
                                border: Border.all(color: UnloopPalette.border),
                              ),
                              child: const SelectableText(
                                '"${NativeBridge.strictUnlockPhrase}"',
                                style: TextStyle(
                                  fontSize: 12.5,
                                  fontWeight: FontWeight.w600,
                                  color: UnloopPalette.ink,
                                ),
                              ),
                            ),
                            const SizedBox(height: 10),
                            TextField(
                              controller: _phraseController,
                              maxLines: 2,
                              decoration: InputDecoration(
                                hintText: 'Type the 50-character phrase...',
                                filled: true,
                                fillColor: UnloopPalette.cardTint,
                                border: OutlineInputBorder(
                                  borderRadius: BorderRadius.circular(14),
                                  borderSide: const BorderSide(
                                    color: UnloopPalette.border,
                                  ),
                                ),
                                enabledBorder: OutlineInputBorder(
                                  borderRadius: BorderRadius.circular(14),
                                  borderSide: const BorderSide(
                                    color: UnloopPalette.border,
                                  ),
                                ),
                              ),
                              onChanged: (_) => setState(() {}),
                            ),
                            const SizedBox(height: 8),
                            Row(
                              children: [
                                Expanded(
                                  child: ClipRRect(
                                    borderRadius: BorderRadius.circular(999),
                                    child: LinearProgressIndicator(
                                      value: (_phraseController.text.length /
                                              NativeBridge
                                                  .strictUnlockPhrase.length)
                                          .clamp(0.0, 1.0),
                                      minHeight: 6,
                                      backgroundColor: UnloopPalette.border,
                                      color: UnloopPalette.ink,
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 10),
                                Text(
                                  '${_phraseController.text.length}/${NativeBridge.strictUnlockPhrase.length}',
                                  style: const TextStyle(
                                    fontSize: 12,
                                    fontWeight: FontWeight.w700,
                                    color: UnloopPalette.muted,
                                    fontFeatures: UnloopPalette.tabularDigits,
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 12),
                            Row(
                              children: [
                                Expanded(
                                  child: OutlinedButton.icon(
                                    onPressed: () async {
                                      final res = await NativeBridge
                                          .requestStrictUnlockWithTimer();
                                      await prefs.refreshStrictStatus();
                                      if (!context.mounted) return;
                                      _showSnack(
                                        context,
                                        res.unlocked
                                            ? 'Strict Mode unlocked for 5 minutes.'
                                            : 'Timer running: ${_formatSeconds(res.remainingSeconds)} left.',
                                      );
                                    },
                                    style: OutlinedButton.styleFrom(
                                      side: const BorderSide(
                                        color: UnloopPalette.borderWarm,
                                      ),
                                    ),
                                    icon: const Icon(
                                      Icons.hourglass_top_rounded,
                                      size: 16,
                                    ),
                                    label: Text(
                                      unlock.pendingRemainingSeconds > 0
                                          ? _formatSeconds(
                                              unlock.pendingRemainingSeconds,
                                            )
                                          : '${_formatMinutes(config.strictCooldownMinutes)} Timer',
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: FilledButton(
                                    onPressed: _phraseController.text ==
                                            NativeBridge.strictUnlockPhrase
                                        ? () async {
                                            final ok = await NativeBridge
                                                .unlockStrictWithPhrase(
                                              _phraseController.text,
                                            );
                                            await prefs.refreshStrictStatus();
                                            if (!context.mounted) return;
                                            if (ok) {
                                              _phraseController.clear();
                                              _showSnack(
                                                context,
                                                'Unlocked for 5 minutes.',
                                              );
                                            }
                                          }
                                        : null,
                                    style: FilledButton.styleFrom(
                                      backgroundColor: UnloopPalette.ink,
                                      foregroundColor: Colors.white,
                                    ),
                                    child: const Text('Unlock'),
                                  ),
                                ),
                              ],
                            ),
                          ],
                        ],
                      ),
                    ),
                  ),
                )
              : const SizedBox.shrink(),
        ),
        const SizedBox(height: 20),

        // Permissions Checklist Section
        const _SectionLabel('PERMISSIONS CHECKLIST'),
        const SizedBox(height: 8),
        Card(
          child: Column(
            children: [
              _PermissionRow(
                label: 'Accessibility Service',
                ready: permissions.accessibility,
                onTap: () => NativeBridge.openAccessibilitySettings(),
              ),
              const Divider(height: 1, indent: 16, endIndent: 16),
              _PermissionRow(
                label: 'Display Over Other Apps',
                ready: permissions.overlay,
                onTap: () => NativeBridge.openPermissionSettings('overlay'),
              ),
              const Divider(height: 1, indent: 16, endIndent: 16),
              _PermissionRow(
                label: 'Usage Stats Access',
                ready: permissions.usageStats,
                onTap: () => NativeBridge.openPermissionSettings('usageStats'),
              ),
              const Divider(height: 1, indent: 16, endIndent: 16),
              _PermissionRow(
                label: 'Battery Optimization',
                ready: permissions.batteryOptimization,
                onTap: () =>
                    NativeBridge.openPermissionSettings('batteryOptimization'),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        // Uninstall Protection & Partner PIN Section
        const _SectionLabel('UNINSTALL PROTECTION'),
        const SizedBox(height: 8),
        Card(
          child: Column(
            children: [
              ListTile(
                leading: const Icon(Icons.pin_outlined, color: UnloopPalette.ink),
                title: Text(
                  config.hasPartnerPin
                      ? 'Accountability Partner PIN (Active)'
                      : 'Set Accountability Partner PIN',
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
                subtitle: const Text(
                  '4–6 digit PIN held by a trusted partner',
                  style: TextStyle(fontSize: 12, color: UnloopPalette.muted),
                ),
                trailing: const Icon(Icons.chevron_right_rounded),
                onTap: () => _showSetPinDialog(context, config.hasPartnerPin),
              ),
              const Divider(height: 1, indent: 16, endIndent: 16),
              SwitchListTile(
                secondary: const Icon(
                  Icons.admin_panel_settings_outlined,
                  color: UnloopPalette.ink,
                ),
                title: const Text(
                  'Device Admin Lock',
                  style: TextStyle(fontWeight: FontWeight.w700),
                ),
                subtitle: const Text(
                  'Prevents impulsive deletion during active Strict Mode',
                  style: TextStyle(fontSize: 12, color: UnloopPalette.muted),
                ),
                value: deviceAdminActive,
                onChanged: (enable) async {
                  if (enable) {
                    final confirmed = await _confirmDeviceAdmin(context);
                    if (confirmed == true) {
                      await NativeBridge.openPermissionSettings('deviceAdmin');
                    }
                  } else {
                    final ok = await NativeBridge.disableDeviceAdmin();
                    await prefs.refreshPermissions();
                    if (!ok && context.mounted) {
                      _showSnack(
                        context,
                        'Unlock Strict Mode first before disabling Uninstall Protection.',
                      );
                    }
                  }
                },
              ),
            ],
          ),
        ),
      ],
    );
  }

  Future<bool?> _confirmDeviceAdmin(BuildContext context) {
    return showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Enable Uninstall Protection?'),
        content: const Text(
          'Unloop uses Android Device Administrator solely to prevent impulsive uninstallation while Strict Mode is active.\n\n'
          'You can deactivate Device Admin anytime from this screen when Strict Mode is off or unlocked.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Continue to Android Prompt'),
          ),
        ],
      ),
    );
  }

  Future<void> _showVerifyPinDialog(BuildContext context) async {
    final ctrl = TextEditingController();
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Enter Partner PIN'),
        content: TextField(
          controller: ctrl,
          keyboardType: TextInputType.number,
          obscureText: true,
          maxLength: 6,
          decoration: const InputDecoration(hintText: '4–6 digit PIN'),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () async {
              final ok = await NativeBridge.verifyPartnerPin(ctrl.text.trim());
              await prefs.refreshStrictStatus();
              if (!ctx.mounted) return;
              Navigator.of(ctx).pop();
              if (context.mounted) {
                _showSnack(
                  context,
                  ok
                      ? 'Partner PIN verified — Strict settings unlocked for 5 minutes.'
                      : 'Incorrect Partner PIN.',
                );
              }
            },
            child: const Text('Unlock'),
          ),
        ],
      ),
    );
  }

  Future<void> _showSetPinDialog(BuildContext context, bool hasExisting) async {
    final currentCtrl = TextEditingController();
    final newCtrl = TextEditingController();
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(hasExisting ? 'Update / Clear Partner PIN' : 'Set Partner PIN'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (hasExisting) ...[
              TextField(
                controller: currentCtrl,
                keyboardType: TextInputType.number,
                obscureText: true,
                maxLength: 6,
                decoration: const InputDecoration(labelText: 'Current PIN'),
              ),
              const SizedBox(height: 8),
            ],
            TextField(
              controller: newCtrl,
              keyboardType: TextInputType.number,
              obscureText: true,
              maxLength: 6,
              decoration: InputDecoration(
                labelText: hasExisting
                    ? 'New 4–6 digit PIN (leave empty to clear)'
                    : 'New 4–6 digit PIN',
              ),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () async {
              final ok = await NativeBridge.setPartnerPin(
                pin: newCtrl.text.trim(),
                currentPin: hasExisting ? currentCtrl.text.trim() : null,
              );
              await prefs.refreshStrictStatus();
              if (!ctx.mounted) return;
              Navigator.of(ctx).pop();
              if (context.mounted) {
                _showSnack(
                  context,
                  ok
                      ? 'Accountability Partner PIN updated.'
                      : 'Invalid PIN (must be 4–6 digits) or wrong current PIN.',
                );
              }
            },
            child: const Text('Save'),
          ),
        ],
      ),
    );
  }

  static String _formatMinutes(int mins) {
    if (mins >= 60 && mins % 60 == 0) return '${mins ~/ 60}h';
    if (mins >= 60) return '${mins ~/ 60}h ${mins % 60}m';
    return '${mins}m';
  }

  static String _formatSeconds(int totalSec) {
    final hrs = totalSec ~/ 3600;
    final mins = (totalSec % 3600) ~/ 60;
    final secs = totalSec % 60;
    if (hrs > 0) return '${hrs}h ${mins}m';
    if (mins > 0) return '${mins}m ${secs}s';
    return '${secs}s';
  }

  static void _showSnack(BuildContext context, String msg) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
  }
}

class _SectionLabel extends StatelessWidget {
  const _SectionLabel(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    return Text(
      text,
      style: const TextStyle(
        fontSize: 11,
        fontWeight: FontWeight.w800,
        letterSpacing: 1.0,
        color: UnloopPalette.muted,
      ),
    );
  }
}

class _PermissionRow extends StatelessWidget {
  const _PermissionRow({
    required this.label,
    required this.ready,
    required this.onTap,
  });

  final String label;
  final bool ready;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      onTap: onTap,
      leading: Icon(
        ready ? Icons.check_circle_rounded : Icons.radio_button_unchecked_rounded,
        size: 20,
        color: ready ? UnloopPalette.moss : UnloopPalette.amber,
      ),
      title: Text(
        label,
        style: const TextStyle(
          fontSize: 14,
          fontWeight: FontWeight.w600,
          color: UnloopPalette.ink,
        ),
      ),
      trailing: Text(
        ready ? '→ [ READY ]' : '→ [ SETUP ]',
        style: TextStyle(
          fontSize: 11.5,
          fontWeight: FontWeight.w700,
          color: ready ? const Color(0xFF0F766E) : const Color(0xFFB45309),
          fontFeatures: UnloopPalette.tabularDigits,
        ),
      ),
    );
  }
}
