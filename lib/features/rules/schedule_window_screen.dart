import 'package:flutter/material.dart';

import '../../core/storage/local_prefs.dart';
import '../../core/theme/unloop_palette.dart';

class ScheduleWindowScreen extends StatelessWidget {
  const ScheduleWindowScreen({super.key, required this.prefs});

  final LocalPrefs prefs;

  @override
  Widget build(BuildContext context) {
    final config = prefs.config;
    final sessionCap = config.sessionCap.clamp(5, 30);
    final dailyCap = config.dailyCap.clamp(5, 100);

    return ListView(
      padding: const EdgeInsets.fromLTRB(20, 14, 20, 32),
      children: [
        Row(
          children: [
            const Expanded(
              child: Text(
                'Caps & Rhythm',
                style: TextStyle(
                  fontSize: 26,
                  fontWeight: FontWeight.w800,
                  letterSpacing: -0.5,
                  color: UnloopPalette.ink,
                ),
              ),
            ),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 5),
              decoration: BoxDecoration(
                color: UnloopPalette.card,
                borderRadius: BorderRadius.circular(999),
                border: Border.all(color: UnloopPalette.border),
              ),
              child: Text(
                config.guiltFreeEnabled ? 'Unloop break on' : 'Daily limit active',
                style: const TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  color: UnloopPalette.muted,
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 16),

        const _SectionLabel('HOW MANY REELS TO STOP?'),
        const SizedBox(height: 8),

        // Session Limit Card with Stepper + Min-5 Slider
        Card(
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          AnimatedSwitcher(
                            duration: const Duration(milliseconds: 200),
                            child: Text(
                              'Session Limit: $sessionCap Reels',
                              key: ValueKey(sessionCap),
                              style: const TextStyle(
                                fontSize: 16,
                                fontWeight: FontWeight.w800,
                                color: UnloopPalette.ink,
                                fontFeatures: UnloopPalette.tabularDigits,
                              ),
                            ),
                          ),
                          const SizedBox(height: 2),
                          const Text(
                            'Scroll threshold before app pauses',
                            style: TextStyle(
                              fontSize: 12,
                              color: UnloopPalette.muted,
                            ),
                          ),
                        ],
                      ),
                    ),
                    _CapStepper(
                      value: sessionCap,
                      min: 5,
                      max: 30,
                      onChanged: (next) async {
                        final ok = await prefs.updateConfig({'sessionCap': next});
                        if (!ok && context.mounted) {
                          _showStrictBlockedSnack(context);
                        }
                      },
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Slider(
                  value: sessionCap.toDouble(),
                  min: 5,
                  max: 30,
                  divisions: 25,
                  label: '$sessionCap',
                  onChanged: (v) async {
                    final next = v.round().clamp(5, 30);
                    final ok = await prefs.updateConfig({'sessionCap': next});
                    if (!ok && context.mounted) {
                      _showStrictBlockedSnack(context);
                    }
                  },
                ),
                const Padding(
                  padding: EdgeInsets.symmetric(horizontal: 6),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text(
                        '5\nMinimum floor',
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w600,
                          color: UnloopPalette.muted,
                          fontFeatures: UnloopPalette.tabularDigits,
                        ),
                      ),
                      Text(
                        '10',
                        style: TextStyle(
                          fontSize: 11,
                          color: UnloopPalette.muted,
                          fontFeatures: UnloopPalette.tabularDigits,
                        ),
                      ),
                      Text(
                        '20',
                        style: TextStyle(
                          fontSize: 11,
                          color: UnloopPalette.muted,
                          fontFeatures: UnloopPalette.tabularDigits,
                        ),
                      ),
                      Text(
                        '30',
                        style: TextStyle(
                          fontSize: 11,
                          color: UnloopPalette.muted,
                          fontFeatures: UnloopPalette.tabularDigits,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),

        // Daily Budget Card
        Card(
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: AnimatedSwitcher(
                        duration: const Duration(milliseconds: 200),
                        child: Text(
                          'Daily Budget: $dailyCap Reels',
                          key: ValueKey(dailyCap),
                          style: const TextStyle(
                            fontSize: 16,
                            fontWeight: FontWeight.w800,
                            color: UnloopPalette.ink,
                            fontFeatures: UnloopPalette.tabularDigits,
                          ),
                        ),
                      ),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 4,
                      ),
                      decoration: BoxDecoration(
                        color: UnloopPalette.amberTint,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: const Text(
                        'Resetting at midnight',
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          color: Color(0xFFB45309),
                        ),
                      ),
                    ),
                  ],
                ),
                Slider(
                  value: dailyCap.toDouble(),
                  min: 5,
                  max: 100,
                  divisions: 19,
                  label: '$dailyCap',
                  onChanged: (v) async {
                    final next = v.round().clamp(5, 100);
                    final ok = await prefs.updateConfig({'dailyCap': next});
                    if (!ok && context.mounted) {
                      _showStrictBlockedSnack(context);
                    }
                  },
                ),
                const Padding(
                  padding: EdgeInsets.symmetric(horizontal: 6),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text(
                        '5 min floor',
                        style: TextStyle(
                          fontSize: 11,
                          color: UnloopPalette.muted,
                          fontFeatures: UnloopPalette.tabularDigits,
                        ),
                      ),
                      Text(
                        '100',
                        style: TextStyle(
                          fontSize: 11,
                          color: UnloopPalette.muted,
                          fontFeatures: UnloopPalette.tabularDigits,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 20),

        const _SectionLabel('GUILT-FREE WINDOW'),
        const SizedBox(height: 8),

        AnimatedContainer(
          duration: const Duration(milliseconds: 240),
          decoration: BoxDecoration(
            color: UnloopPalette.card,
            borderRadius: BorderRadius.circular(22),
            border: Border.all(
              color: config.guiltFreeEnabled
                  ? UnloopPalette.coral.withValues(alpha: 0.4)
                  : UnloopPalette.border,
            ),
          ),
          padding: const EdgeInsets.all(18),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  const Expanded(
                    child: Text(
                      'Unloop Break',
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w700,
                        color: UnloopPalette.ink,
                      ),
                    ),
                  ),
                  Switch(
                    value: config.guiltFreeEnabled,
                    onChanged: (value) async {
                      final ok = await prefs.updateConfig({
                        'guiltFreeEnabled': value,
                      });
                      if (!ok && context.mounted) {
                        _showStrictBlockedSnack(context);
                      }
                    },
                  ),
                ],
              ),
              const SizedBox(height: 6),
              Row(
                children: [
                  Expanded(
                    child: _TimeButton(
                      label: 'Starts',
                      timeText: _format24h(config.guiltFreeStartMinutes),
                      onTap: () => _pickTime(
                        context: context,
                        initialMinutes: config.guiltFreeStartMinutes,
                        key: 'guiltFreeStartMinutes',
                      ),
                    ),
                  ),
                  const Padding(
                    padding: EdgeInsets.symmetric(horizontal: 10),
                    child: Text(
                      '–',
                      style: TextStyle(
                        fontSize: 22,
                        fontWeight: FontWeight.w700,
                        color: UnloopPalette.ink,
                      ),
                    ),
                  ),
                  Expanded(
                    child: _TimeButton(
                      label: 'Ends',
                      timeText: _format24h(config.guiltFreeEndMinutes),
                      onTap: () => _pickTime(
                        context: context,
                        initialMinutes: config.guiltFreeEndMinutes,
                        key: 'guiltFreeEndMinutes',
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              const Text(
                'Feed blocks pause automatically during your scheduled window.',
                style: TextStyle(fontSize: 12, color: UnloopPalette.muted),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),

        // Cooldown Duration Card
        Card(
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    const Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Cooldown Duration',
                            style: TextStyle(
                              fontSize: 16,
                              fontWeight: FontWeight.w700,
                              color: UnloopPalette.ink,
                            ),
                          ),
                          Text(
                            'Time locked out after hitting session limit',
                            style: TextStyle(
                              fontSize: 12,
                              color: UnloopPalette.muted,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 12,
                        vertical: 6,
                      ),
                      decoration: BoxDecoration(
                        color: UnloopPalette.canvasWarm,
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: UnloopPalette.border),
                      ),
                      child: Text(
                        '${config.cooldownMinutes} minutes',
                        style: const TextStyle(
                          fontSize: 13,
                          fontWeight: FontWeight.w700,
                          color: UnloopPalette.ink,
                          fontFeatures: UnloopPalette.tabularDigits,
                        ),
                      ),
                    ),
                  ],
                ),
                Slider(
                  value: config.cooldownMinutes.clamp(5, 120).toDouble(),
                  min: 5,
                  max: 120,
                  divisions: 23,
                  label: '${config.cooldownMinutes}m',
                  onChanged: (v) async {
                    final ok = await prefs.updateConfig({
                      'cooldownMinutes': v.round(),
                    });
                    if (!ok && context.mounted) {
                      _showStrictBlockedSnack(context);
                    }
                  },
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }

  Future<void> _pickTime({
    required BuildContext context,
    required int initialMinutes,
    required String key,
  }) async {
    final picked = await showTimePicker(
      context: context,
      initialTime: TimeOfDay(
        hour: initialMinutes ~/ 60,
        minute: initialMinutes % 60,
      ),
    );
    if (picked == null) return;
    final mins = picked.hour * 60 + picked.minute;
    final ok = await prefs.updateConfig({key: mins});
    if (!ok && context.mounted) {
      _showStrictBlockedSnack(context);
    }
  }

  static String _format24h(int minutesFromMidnight) {
    final h24 = (minutesFromMidnight ~/ 60) % 24;
    final m = minutesFromMidnight % 60;
    return '${h24.toString().padLeft(2, '0')}:${m.toString().padLeft(2, '0')}';
  }

  static void _showStrictBlockedSnack(BuildContext context) {
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text(
          'Strict Mode is locked. Unlock it in the Strict tab before loosening limits.',
        ),
      ),
    );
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

class _CapStepper extends StatelessWidget {
  const _CapStepper({
    required this.value,
    required this.min,
    required this.max,
    required this.onChanged,
  });

  final int value;
  final int min;
  final int max;
  final ValueChanged<int> onChanged;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: UnloopPalette.canvasWarm,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: UnloopPalette.border),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          IconButton(
            constraints: const BoxConstraints(minWidth: 32, minHeight: 32),
            padding: EdgeInsets.zero,
            onPressed: value > min ? () => onChanged(value - 1) : null,
            icon: const Icon(Icons.remove_rounded, size: 16),
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 6),
            child: Text(
              '$value',
              style: const TextStyle(
                fontSize: 14,
                fontWeight: FontWeight.w800,
                color: UnloopPalette.ink,
                fontFeatures: UnloopPalette.tabularDigits,
              ),
            ),
          ),
          IconButton(
            constraints: const BoxConstraints(minWidth: 32, minHeight: 32),
            padding: EdgeInsets.zero,
            onPressed: value < max ? () => onChanged(value + 1) : null,
            icon: const Icon(Icons.add_rounded, size: 16),
          ),
        ],
      ),
    );
  }
}

class _TimeButton extends StatelessWidget {
  const _TimeButton({
    required this.label,
    required this.timeText,
    required this.onTap,
  });

  final String label;
  final String timeText;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return OutlinedButton(
      onPressed: onTap,
      style: OutlinedButton.styleFrom(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
        side: const BorderSide(color: UnloopPalette.border),
        backgroundColor: UnloopPalette.cardTint,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            label,
            style: const TextStyle(fontSize: 10.5, color: UnloopPalette.muted),
          ),
          Text(
            timeText,
            style: const TextStyle(
              fontSize: 22,
              fontWeight: FontWeight.w800,
              color: UnloopPalette.ink,
              fontFeatures: UnloopPalette.tabularDigits,
            ),
          ),
        ],
      ),
    );
  }
}
