import 'package:flutter/material.dart';

import '../../core/bridge/native_bridge.dart';
import '../../core/storage/local_prefs.dart';
import '../../core/theme/unloop_palette.dart';

class DashboardScreen extends StatefulWidget {
  const DashboardScreen({
    super.key,
    required this.prefs,
    required this.onOpenPermissions,
    required this.onOpenRules,
  });

  final LocalPrefs prefs;
  final VoidCallback onOpenPermissions;
  final VoidCallback onOpenRules;

  @override
  State<DashboardScreen> createState() => _DashboardScreenState();
}

class _DashboardScreenState extends State<DashboardScreen>
    with SingleTickerProviderStateMixin {
  late final AnimationController _breathController;
  late final Animation<double> _breathAnimation;
  int? _expandedMilestone;

  @override
  void initState() {
    super.initState();
    _breathController = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 4800),
    )..repeat(reverse: true);
    _breathAnimation = CurvedAnimation(
      parent: _breathController,
      curve: Curves.easeInOutSine,
    );
  }

  @override
  void dispose() {
    _breathController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final stats = widget.prefs.stats;
    final config = widget.prefs.config;
    final permissions = widget.prefs.permissions;

    final shieldReady = permissions.allCoreGranted;
    final ringColor = stats.isDailyLocked || stats.isInCooldown
        ? UnloopPalette.coralBright
        : stats.dailyCount >= 10
            ? UnloopPalette.amber
            : UnloopPalette.coral;

    return RefreshIndicator(
      color: UnloopPalette.coral,
      onRefresh: widget.prefs.refreshAll,
      child: ListView(
        padding: const EdgeInsets.fromLTRB(20, 14, 20, 32),
        children: [
          // Top Header Row
          Row(
            children: [
              Container(
                width: 34,
                height: 34,
                decoration: const BoxDecoration(
                  color: UnloopPalette.ink,
                  shape: BoxShape.circle,
                ),
                alignment: Alignment.center,
                child: const Text(
                  'UN',
                  style: TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w800,
                    color: Colors.white,
                    letterSpacing: 0.4,
                  ),
                ),
              ),
              const SizedBox(width: 10),
              const Expanded(
                child: Text(
                  'Unloop',
                  style: TextStyle(
                    fontSize: 22,
                    fontWeight: FontWeight.w800,
                    letterSpacing: -0.5,
                    color: UnloopPalette.ink,
                  ),
                ),
              ),
              InkWell(
                onTap: widget.onOpenPermissions,
                borderRadius: BorderRadius.circular(999),
                child: AnimatedContainer(
                  duration: const Duration(milliseconds: 260),
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 6,
                  ),
                  decoration: BoxDecoration(
                    color: shieldReady
                        ? UnloopPalette.mossTint
                        : UnloopPalette.amberTint,
                    borderRadius: BorderRadius.circular(999),
                    border: Border.all(
                      color: shieldReady
                          ? UnloopPalette.moss.withValues(alpha: 0.35)
                          : UnloopPalette.amber.withValues(alpha: 0.45),
                    ),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Container(
                        width: 7,
                        height: 7,
                        decoration: BoxDecoration(
                          shape: BoxShape.circle,
                          color: shieldReady
                              ? UnloopPalette.moss
                              : UnloopPalette.amber,
                        ),
                      ),
                      const SizedBox(width: 6),
                      Text(
                        shieldReady ? 'Shield active' : 'Setup needed',
                        style: TextStyle(
                          fontSize: 12,
                          fontWeight: FontWeight.w700,
                          color: shieldReady
                              ? const Color(0xFF0F766E)
                              : const Color(0xFFB45309),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),

          AnimatedSize(
            duration: const Duration(milliseconds: 260),
            curve: Curves.easeOutCubic,
            child: !shieldReady
                ? Padding(
                    padding: const EdgeInsets.only(bottom: 14),
                    child: _PermissionAlertCard(
                      permissions: permissions,
                      onTap: widget.onOpenPermissions,
                    ),
                  )
                : const SizedBox.shrink(),
          ),

          // Hero Breathing Counter Card + 10 / 20 Milestone Stepper
          _HeroCounterCard(
            breathAnimation: _breathAnimation,
            stats: stats,
            cooldownMinutes: config.cooldownMinutes,
            ringColor: ringColor,
            expandedMilestone: _expandedMilestone,
            onToggleMilestone: (m) {
              setState(() {
                _expandedMilestone = _expandedMilestone == m ? null : m;
              });
            },
          ),
          const SizedBox(height: 14),

          // Status Chips (when active)
          _StatusChipsRow(
            stats: stats,
            strictMode: config.strictModeEnabled,
          ),

          // Side-by-side Editorial Stat Tiles
          Row(
            children: [
              Expanded(
                child: _StatTile(
                  icon: Icons.schedule_rounded,
                  iconBg: UnloopPalette.canvasWarm,
                  iconColor: UnloopPalette.ink,
                  value: '${_formatDuration(stats.timeSavedSeconds)} saved',
                  subtitle: 'Time reclaimed · ${stats.reelsBlockedToday} blocked',
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: _StatTile(
                  icon: Icons.show_chart_rounded,
                  iconBg: UnloopPalette.mossTint,
                  iconColor: const Color(0xFF0F766E),
                  value: '${stats.sessionCount} / ${stats.sessionCap} session',
                  subtitle: 'Focus score ${stats.focusScore}/100',
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),

          // Warm Blush Replacement App Launch Card
          Container(
            decoration: BoxDecoration(
              color: UnloopPalette.cardBlush,
              borderRadius: BorderRadius.circular(22),
              border: Border.all(
                color: UnloopPalette.coral.withValues(alpha: 0.22),
              ),
            ),
            padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 16),
            child: Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text(
                        'LAUNCH REPLACEMENT APP',
                        style: TextStyle(
                          fontSize: 10,
                          fontWeight: FontWeight.w800,
                          letterSpacing: 0.9,
                          color: UnloopPalette.ink,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        config.replacementAppName.isNotEmpty
                            ? 'Open ${config.replacementAppName}'
                            : 'Choose Kindle, Notion, Anki, or a reader',
                        style: const TextStyle(
                          fontSize: 14,
                          fontWeight: FontWeight.w600,
                          color: UnloopPalette.ink,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 12),
                FilledButton(
                  onPressed: () {
                    if (config.replacementPackage.isNotEmpty) {
                      NativeBridge.launchReplacementApp(
                        config.replacementPackage,
                      );
                    } else {
                      widget.onOpenRules();
                    }
                  },
                  style: FilledButton.styleFrom(
                    backgroundColor: UnloopPalette.ink,
                    foregroundColor: Colors.white,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 16,
                      vertical: 12,
                    ),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                    ),
                  ),
                  child: Text(
                    config.replacementPackage.isNotEmpty ? 'Open' : 'Pick',
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

String _formatDuration(int totalSeconds) {
  final mins = totalSeconds ~/ 60;
  final secs = totalSeconds % 60;
  if (mins >= 60) {
    final hrs = mins ~/ 60;
    final remMins = mins % 60;
    return '${hrs}h ${remMins}m';
  }
  if (mins > 0) return '${mins}m';
  return '${secs}s';
}

class _HeroCounterCard extends StatelessWidget {
  const _HeroCounterCard({
    required this.breathAnimation,
    required this.stats,
    required this.cooldownMinutes,
    required this.ringColor,
    required this.expandedMilestone,
    required this.onToggleMilestone,
  });

  final Animation<double> breathAnimation;
  final DashboardStats stats;
  final int cooldownMinutes;
  final Color ringColor;
  final int? expandedMilestone;
  final ValueChanged<int> onToggleMilestone;

  @override
  Widget build(BuildContext context) {
    final remainingInSession =
        (stats.sessionCap - stats.sessionCount).clamp(0, stats.sessionCap);
    final ringProgress = stats.dailyCap > 0
        ? (stats.dailyCount / stats.dailyCap).clamp(0.0, 1.0)
        : 0.0;

    final String statusLine;
    if (stats.isGuiltFreeActive) {
      statusLine = 'Guilt-free window active · blocks relaxed';
    } else if (stats.isDailyLocked) {
      statusLine = 'Daily budget reached · resetting at midnight';
    } else if (stats.isInCooldown) {
      statusLine =
          'Cooldown active · ${_formatDuration(stats.cooldownRemainingSeconds)} remaining';
    } else {
      statusLine =
          '$remainingInSession left until $cooldownMinutes-min break';
    }

    final formattedCount = stats.dailyCount.toString().padLeft(2, '0');

    return Card(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 24, 20, 20),
        child: Column(
          children: [
            // Breathing Ring & Live Tabular Counter
            AnimatedBuilder(
              animation: breathAnimation,
              builder: (context, child) {
                final scale = 1.0 + (breathAnimation.value * 0.032);
                final haloAlpha = 0.06 + (breathAnimation.value * 0.10);
                return Transform.scale(
                  scale: scale,
                  child: Container(
                    width: 196,
                    height: 196,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      boxShadow: [
                        BoxShadow(
                          color: ringColor.withValues(alpha: haloAlpha),
                          blurRadius: 28,
                          spreadRadius: 4,
                        ),
                      ],
                    ),
                    child: child,
                  ),
                );
              },
              child: TweenAnimationBuilder<double>(
                tween: Tween(end: ringProgress),
                duration: const Duration(milliseconds: 550),
                curve: Curves.easeOutCubic,
                builder: (context, animatedRatio, _) {
                  return Stack(
                    alignment: Alignment.center,
                    children: [
                      SizedBox(
                        width: 184,
                        height: 184,
                        child: CircularProgressIndicator(
                          value: animatedRatio,
                          strokeWidth: 13,
                          backgroundColor: UnloopPalette.border,
                          color: ringColor,
                          strokeCap: StrokeCap.round,
                        ),
                      ),
                      Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          AnimatedSwitcher(
                            duration: const Duration(milliseconds: 300),
                            transitionBuilder: (child, anim) => SlideTransition(
                              position: Tween<Offset>(
                                begin: const Offset(0, 0.28),
                                end: Offset.zero,
                              ).animate(anim),
                              child:
                                  FadeTransition(opacity: anim, child: child),
                            ),
                            child: Text(
                              formattedCount,
                              key: ValueKey(stats.dailyCount),
                              style: const TextStyle(
                                fontSize: 48,
                                fontWeight: FontWeight.w800,
                                height: 1.0,
                                letterSpacing: -1.5,
                                color: UnloopPalette.ink,
                                fontFeatures: UnloopPalette.tabularDigits,
                              ),
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            '/ ${stats.dailyCap}',
                            style: const TextStyle(
                              fontSize: 16,
                              fontWeight: FontWeight.w700,
                              color: UnloopPalette.muted,
                              fontFeatures: UnloopPalette.tabularDigits,
                            ),
                          ),
                          const SizedBox(height: 4),
                          const Text(
                            'Reels watched today',
                            style: TextStyle(
                              fontSize: 12,
                              fontWeight: FontWeight.w500,
                              color: UnloopPalette.muted,
                            ),
                          ),
                        ],
                      ),
                    ],
                  );
                },
              ),
            ),
            const SizedBox(height: 14),
            AnimatedSwitcher(
              duration: const Duration(milliseconds: 240),
              child: Text(
                statusLine,
                key: ValueKey(statusLine),
                textAlign: TextAlign.center,
                style: const TextStyle(
                  fontSize: 13,
                  fontWeight: FontWeight.w600,
                  color: UnloopPalette.ink,
                  fontFeatures: UnloopPalette.tabularDigits,
                ),
              ),
            ),
            const SizedBox(height: 18),

            // Milestone Stepper Track (5 min floor -> 10 reels -> 20 reels)
            _EditorialMilestoneTrack(
              dailyCount: stats.dailyCount,
              milestone10Reached: stats.milestone10Reached,
              milestone20Reached: stats.milestone20Reached,
              minStopThreshold: stats.minStopThreshold,
              expandedMilestone: expandedMilestone,
              onToggleMilestone: onToggleMilestone,
            ),
          ],
        ),
      ),
    );
  }
}

class _EditorialMilestoneTrack extends StatelessWidget {
  const _EditorialMilestoneTrack({
    required this.dailyCount,
    required this.milestone10Reached,
    required this.milestone20Reached,
    required this.minStopThreshold,
    required this.expandedMilestone,
    required this.onToggleMilestone,
  });

  final int dailyCount;
  final bool milestone10Reached;
  final bool milestone20Reached;
  final int minStopThreshold;
  final int? expandedMilestone;
  final ValueChanged<int> onToggleMilestone;

  @override
  Widget build(BuildContext context) {
    final floorReached = dailyCount >= minStopThreshold;
    final progress = (dailyCount / 20.0).clamp(0.0, 1.0);

    return Container(
      padding: const EdgeInsets.fromLTRB(14, 14, 14, 12),
      decoration: BoxDecoration(
        color: UnloopPalette.cardTint,
        borderRadius: BorderRadius.circular(18),
        border: Border.all(color: UnloopPalette.border),
      ),
      child: Column(
        children: [
          TweenAnimationBuilder<double>(
            tween: Tween(end: progress),
            duration: const Duration(milliseconds: 500),
            curve: Curves.easeOutCubic,
            builder: (context, animatedValue, _) {
              return ClipRRect(
                borderRadius: BorderRadius.circular(999),
                child: LinearProgressIndicator(
                  value: animatedValue,
                  minHeight: 6,
                  backgroundColor: UnloopPalette.border,
                  color: milestone20Reached
                      ? UnloopPalette.coral
                      : milestone10Reached
                          ? UnloopPalette.amber
                          : UnloopPalette.moss,
                ),
              );
            },
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              Expanded(
                child: _MilestoneNode(
                  label: '$minStopThreshold min floor',
                  reached: floorReached,
                  activeColor: UnloopPalette.ink,
                  onTap: () => onToggleMilestone(minStopThreshold),
                ),
              ),
              Expanded(
                child: _MilestoneNode(
                  label: '10 reels',
                  reached: milestone10Reached,
                  activeColor: UnloopPalette.amber,
                  onTap: () => onToggleMilestone(10),
                ),
              ),
              Expanded(
                child: _MilestoneNode(
                  label: '20 reels',
                  reached: milestone20Reached,
                  activeColor: UnloopPalette.coral,
                  onTap: () => onToggleMilestone(20),
                ),
              ),
            ],
          ),
          AnimatedCrossFade(
            firstChild: const SizedBox.shrink(),
            secondChild: Padding(
              padding: const EdgeInsets.only(top: 10),
              child: Container(
                width: double.infinity,
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: UnloopPalette.canvasWarm,
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Text(
                  expandedMilestone == 20
                      ? '20 reels watched today — a gentle cue to pause and switch to your replacement app.'
                      : expandedMilestone == 10
                          ? '10 reels watched today — check in with yourself: are you still choosing this?'
                          : '$minStopThreshold reels is the minimum floor before Unloop pauses a feed.',
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    fontSize: 11.5,
                    color: UnloopPalette.ink,
                  ),
                ),
              ),
            ),
            crossFadeState: expandedMilestone != null
                ? CrossFadeState.showSecond
                : CrossFadeState.showFirst,
            duration: const Duration(milliseconds: 220),
          ),
        ],
      ),
    );
  }
}

class _MilestoneNode extends StatelessWidget {
  const _MilestoneNode({
    required this.label,
    required this.reached,
    required this.activeColor,
    required this.onTap,
  });

  final String label;
  final bool reached;
  final Color activeColor;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(12),
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 2),
        child: Column(
          children: [
            AnimatedContainer(
              duration: const Duration(milliseconds: 280),
              width: 24,
              height: 24,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: reached ? activeColor : UnloopPalette.card,
                border: Border.all(
                  color: reached ? activeColor : UnloopPalette.borderWarm,
                  width: 2,
                ),
                boxShadow: reached
                    ? [
                        BoxShadow(
                          color: activeColor.withValues(alpha: 0.28),
                          blurRadius: 8,
                        ),
                      ]
                    : null,
              ),
              child: Icon(
                reached ? Icons.check_rounded : Icons.circle,
                size: reached ? 14 : 6,
                color: reached ? Colors.white : UnloopPalette.borderWarm,
              ),
            ),
            const SizedBox(height: 5),
            Text(
              label,
              style: TextStyle(
                fontSize: 11,
                fontWeight: reached ? FontWeight.w700 : FontWeight.w500,
                color: reached ? activeColor : UnloopPalette.muted,
                fontFeatures: UnloopPalette.tabularDigits,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _StatTile extends StatelessWidget {
  const _StatTile({
    required this.icon,
    required this.iconBg,
    required this.iconColor,
    required this.value,
    required this.subtitle,
  });

  final IconData icon;
  final Color iconBg;
  final Color iconColor;
  final String value;
  final String subtitle;

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              padding: const EdgeInsets.all(8),
              decoration: BoxDecoration(
                color: iconBg,
                borderRadius: BorderRadius.circular(10),
              ),
              child: Icon(icon, size: 18, color: iconColor),
            ),
            const SizedBox(height: 12),
            AnimatedSwitcher(
              duration: const Duration(milliseconds: 260),
              child: Text(
                value,
                key: ValueKey(value),
                style: const TextStyle(
                  fontSize: 17,
                  fontWeight: FontWeight.w800,
                  color: UnloopPalette.ink,
                  fontFeatures: UnloopPalette.tabularDigits,
                ),
              ),
            ),
            const SizedBox(height: 3),
            Text(
              subtitle,
              style: const TextStyle(
                fontSize: 11.5,
                color: UnloopPalette.muted,
                fontFeatures: UnloopPalette.tabularDigits,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _PermissionAlertCard extends StatelessWidget {
  const _PermissionAlertCard({
    required this.permissions,
    required this.onTap,
  });

  final PermissionsStatus permissions;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final missing = <String>[
      if (!permissions.accessibility) 'Accessibility',
      if (!permissions.overlay) 'Overlay',
      if (!permissions.usageStats) 'Usage Access',
    ];
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(18),
      child: Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: UnloopPalette.amberTint,
          borderRadius: BorderRadius.circular(18),
          border: Border.all(
            color: UnloopPalette.amber.withValues(alpha: 0.45),
          ),
        ),
        child: Row(
          children: [
            const Icon(
              Icons.warning_amber_rounded,
              color: Color(0xFFB45309),
              size: 24,
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text(
                    'Finish Setup to Activate Shield',
                    style: TextStyle(
                      fontWeight: FontWeight.w700,
                      color: UnloopPalette.ink,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    'Missing: ${missing.join(', ')}',
                    style: const TextStyle(
                      fontSize: 12,
                      color: Color(0xFF92400E),
                    ),
                  ),
                ],
              ),
            ),
            const Icon(
              Icons.chevron_right_rounded,
              color: Color(0xFFB45309),
            ),
          ],
        ),
      ),
    );
  }
}

class _StatusChipsRow extends StatelessWidget {
  const _StatusChipsRow({
    required this.stats,
    required this.strictMode,
  });

  final DashboardStats stats;
  final bool strictMode;

  @override
  Widget build(BuildContext context) {
    final chips = <Widget>[
      if (stats.isGuiltFreeActive)
        const _StatusChip(
          label: 'Guilt-Free Window',
          bg: UnloopPalette.mossTint,
          fg: Color(0xFF0F766E),
          icon: Icons.self_improvement_rounded,
        ),
      if (stats.isGreyscaleActive)
        const _StatusChip(
          label: '80% Visual Dimmer',
          bg: UnloopPalette.amberTint,
          fg: Color(0xFFB45309),
          icon: Icons.contrast_rounded,
        ),
      if (stats.isInCooldown)
        const _StatusChip(
          label: 'Cooldown Active',
          bg: UnloopPalette.coralTint,
          fg: UnloopPalette.coral,
          icon: Icons.hourglass_bottom_rounded,
        ),
      if (stats.isDailyLocked)
        const _StatusChip(
          label: 'Daily Locked',
          bg: UnloopPalette.coralTint,
          fg: UnloopPalette.coralBright,
          icon: Icons.lock_clock_rounded,
        ),
      if (strictMode)
        const _StatusChip(
          label: 'Strict Mode ON',
          bg: UnloopPalette.mossTint,
          fg: Color(0xFF0F766E),
          icon: Icons.verified_user_rounded,
        ),
    ];

    if (chips.isEmpty) return const SizedBox.shrink();

    return Padding(
      padding: const EdgeInsets.only(bottom: 14),
      child: Wrap(
        spacing: 8,
        runSpacing: 8,
        children: chips,
      ),
    );
  }
}

class _StatusChip extends StatelessWidget {
  const _StatusChip({
    required this.label,
    required this.bg,
    required this.fg,
    required this.icon,
  });

  final String label;
  final Color bg;
  final Color fg;
  final IconData icon;

  @override
  Widget build(BuildContext context) {
    return AnimatedContainer(
      duration: const Duration(milliseconds: 220),
      padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 6),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
        border: Border.all(color: fg.withValues(alpha: 0.25)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 14, color: fg),
          const SizedBox(width: 6),
          Text(
            label,
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w600,
              color: fg,
            ),
          ),
        ],
      ),
    );
  }
}
