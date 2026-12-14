import 'package:flutter/material.dart';

import '../../core/bridge/native_bridge.dart';
import '../../core/storage/local_prefs.dart';
import '../../core/theme/unloop_palette.dart';
import '../../core/widgets/brand_app_icon.dart';

class FeedRulesScreen extends StatelessWidget {
  const FeedRulesScreen({super.key, required this.prefs});

  final LocalPrefs prefs;

  static const _appEntries = [
    (
      key: 'com.instagram.android',
      title: 'Instagram Reels',
      subtitle: 'DM Reels allowed; swiping next is blocked when capped',
      brandType: BrandFeedType.instagram,
    ),
    (
      key: 'com.google.android.youtube',
      title: 'YouTube Shorts',
      subtitle: 'Keeps long-form lectures and search accessible',
      brandType: BrandFeedType.youtube,
    ),
    (
      key: 'com.snapchat.android',
      title: 'Snapchat Spotlight',
      subtitle: 'Keeps Chats & Snaps working while capping Spotlight',
      brandType: BrandFeedType.snapchat,
    ),
    (
      key: 'browser_urls',
      title: 'Browser (/reels, /shorts)',
      subtitle:
          'Blocks instagram.com/reels, /reel/ & youtube.com/shorts across browsers',
      brandType: BrandFeedType.browser,
    ),
  ];

  @override
  Widget build(BuildContext context) {
    final config = prefs.config;
    final activeCount = _appEntries
        .where((e) => config.enabledApps[e.key] ?? true)
        .length;

    return ListView(
      padding: const EdgeInsets.fromLTRB(20, 14, 20, 32),
      children: [
        Row(
          children: [
            const Expanded(
              child: Text(
                'Feed Scope',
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
                '$activeCount sources guarded',
                style: const TextStyle(
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  color: UnloopPalette.muted,
                  fontFeatures: UnloopPalette.tabularDigits,
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 16),

        const _SectionLabel('CORE FEEDS TO BLOCK'),
        const SizedBox(height: 8),
        Card(
          child: Column(
            children: [
              for (var i = 0; i < _appEntries.length; i++) ...[
                _EditorialToggleTile(
                  brandType: _appEntries[i].brandType,
                  title: _appEntries[i].title,
                  subtitle: _appEntries[i].subtitle,
                  value: config.enabledApps[_appEntries[i].key] ?? true,
                  onChanged: (value) async {
                    final ok = await prefs.updateConfig({
                      'enabledApps': {_appEntries[i].key: value},
                    });
                    if (!ok && context.mounted) {
                      _showStrictBlockedSnack(context);
                    }
                  },
                ),
                if (i < _appEntries.length - 1)
                  const Divider(height: 1, indent: 16, endIndent: 16),
              ],
            ],
          ),
        ),
        const SizedBox(height: 20),

        const _SectionLabel('BEHAVIOURAL FRICTION'),
        const SizedBox(height: 8),
        Card(
          child: Column(
            children: [
              SwitchListTile(
                secondary: const Icon(
                  Icons.psychology_alt_outlined,
                  color: UnloopPalette.ink,
                ),
                title: const Text(
                  '3s Intentionality Pause',
                  style: TextStyle(fontWeight: FontWeight.w700),
                ),
                subtitle: const Text(
                  'Prompt "Why are you here?" before opening Instagram or YouTube',
                  style: TextStyle(fontSize: 12, color: UnloopPalette.muted),
                ),
                value: config.intentionalityPromptEnabled,
                onChanged: (value) async {
                  final ok = await prefs.updateConfig({
                    'intentionalityPromptEnabled': value,
                  });
                  if (!ok && context.mounted) {
                    _showStrictBlockedSnack(context);
                  }
                },
              ),
              const Divider(height: 1, indent: 16, endIndent: 16),
              SwitchListTile(
                secondary: const Icon(
                  Icons.contrast_rounded,
                  color: UnloopPalette.ink,
                ),
                title: const Text(
                  '80% Visual Dimmer',
                  style: TextStyle(fontWeight: FontWeight.w700),
                ),
                subtitle: const Text(
                  'Fade screen stimulation when close to your cap',
                  style: TextStyle(fontSize: 12, color: UnloopPalette.muted),
                ),
                value: config.greyscaleDimmerEnabled,
                onChanged: (value) async {
                  final ok = await prefs.updateConfig({
                    'greyscaleDimmerEnabled': value,
                  });
                  if (!ok && context.mounted) {
                    _showStrictBlockedSnack(context);
                  }
                },
              ),
              const Divider(height: 1, indent: 16, endIndent: 16),
              ListTile(
                leading: const Icon(
                  Icons.chat_bubble_outline_rounded,
                  color: UnloopPalette.moss,
                ),
                title: const Text(
                  'Allow First Reel from DMs',
                  style: TextStyle(fontWeight: FontWeight.w700),
                ),
                subtitle: const Text(
                  'Allows DM watch, blocks vertical swipe when capped',
                  style: TextStyle(fontSize: 12, color: UnloopPalette.muted),
                ),
                trailing: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 4,
                  ),
                  decoration: BoxDecoration(
                    color: UnloopPalette.mossTint,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: const Text(
                    'Always on',
                    style: TextStyle(
                      fontSize: 11,
                      fontWeight: FontWeight.w700,
                      color: Color(0xFF0F766E),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        // Payment Pause Helper Card (UPI / Google Pay)
        const _SectionLabel('PAYMENT PAUSE'),
        const SizedBox(height: 8),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    const Expanded(
                      child: Text(
                        'Payment Safe Mode',
                        style: TextStyle(
                          fontSize: 16,
                          fontWeight: FontWeight.w800,
                          color: UnloopPalette.ink,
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
                      child: const Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Icon(
                            Icons.warning_amber_rounded,
                            size: 13,
                            color: Color(0xFFB45309),
                          ),
                          SizedBox(width: 4),
                          Text(
                            'UPI & Google Pay',
                            style: TextStyle(
                              fontSize: 11,
                              fontWeight: FontWeight.w700,
                              color: Color(0xFFB45309),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                const Text(
                  "Turn off Unloop's Accessibility Service before paying — and reboot if Google Pay still shows a safety block — to avoid UPI/Google Pay accessibility blocks.",
                  style: TextStyle(
                    fontSize: 12.5,
                    height: 1.4,
                    color: UnloopPalette.muted,
                  ),
                ),
                const SizedBox(height: 14),
                SizedBox(
                  width: double.infinity,
                  child: FilledButton.icon(
                    onPressed: NativeBridge.openAccessibilitySettings,
                    icon: const Icon(Icons.accessibility_new_rounded, size: 18),
                    label: const Text('Pause for Payment'),
                    style: FilledButton.styleFrom(
                      backgroundColor: UnloopPalette.ink,
                      foregroundColor: Colors.white,
                      padding: const EdgeInsets.symmetric(vertical: 14),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(14),
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 20),

        const _SectionLabel('ACTIVE REPLACEMENT APP'),
        const SizedBox(height: 8),
        Card(
          child: ListTile(
            contentPadding: const EdgeInsets.symmetric(
              horizontal: 18,
              vertical: 8,
            ),
            leading: const Icon(
              Icons.auto_stories_rounded,
              color: UnloopPalette.moss,
            ),
            title: Text(
              config.replacementAppName.isNotEmpty
                  ? config.replacementAppName
                  : 'Select Productive Replacement App',
              style: const TextStyle(fontWeight: FontWeight.w700),
            ),
            subtitle: Text(
              config.replacementPackage.isNotEmpty
                  ? config.replacementPackage
                  : 'Shown as a one-tap launch button on the Cooldown screen',
              style: const TextStyle(fontSize: 12, color: UnloopPalette.muted),
            ),
            trailing: const Icon(Icons.chevron_right_rounded),
            onTap: () => _pickReplacementApp(context),
          ),
        ),
      ],
    );
  }

  Future<void> _pickReplacementApp(BuildContext context) async {
    final apps = await NativeBridge.getInstalledReplacementApps();
    if (!context.mounted) return;

    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      backgroundColor: UnloopPalette.card,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
      builder: (ctx) => _ReplacementPickerSheet(
        apps: apps,
        selectedPkg: prefs.config.replacementPackage,
        onSelected: (app) async {
          await prefs.updateConfig({
            'replacementPackage': app.packageName,
            'replacementAppName': app.appName,
          });
          if (ctx.mounted) Navigator.of(ctx).pop();
        },
      ),
    );
  }

  static void _showStrictBlockedSnack(BuildContext context) {
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text(
          'Strict Mode is locked. Unlock it in the Strict tab before loosening rules.',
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

class _EditorialToggleTile extends StatelessWidget {
  const _EditorialToggleTile({
    required this.brandType,
    required this.title,
    required this.subtitle,
    required this.value,
    required this.onChanged,
  });

  final BrandFeedType brandType;
  final String title;
  final String subtitle;
  final bool value;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    return AnimatedContainer(
      duration: const Duration(milliseconds: 220),
      color: value
          ? UnloopPalette.coralTint.withValues(alpha: 0.25)
          : Colors.transparent,
      child: SwitchListTile(
        secondary: Opacity(
          opacity: value ? 1.0 : 0.45,
          child: BrandAppIcon(type: brandType, size: 32),
        ),
        title: Text(
          title,
          style: const TextStyle(
            fontWeight: FontWeight.w700,
            color: UnloopPalette.ink,
          ),
        ),
        subtitle: Text(
          subtitle,
          style: const TextStyle(fontSize: 12, color: UnloopPalette.muted),
        ),
        value: value,
        onChanged: onChanged,
      ),
    );
  }
}

class _ReplacementPickerSheet extends StatefulWidget {
  const _ReplacementPickerSheet({
    required this.apps,
    required this.selectedPkg,
    required this.onSelected,
  });

  final List<InstalledAppInfo> apps;
  final String selectedPkg;
  final ValueChanged<InstalledAppInfo> onSelected;

  @override
  State<_ReplacementPickerSheet> createState() =>
      _ReplacementPickerSheetState();
}

class _ReplacementPickerSheetState extends State<_ReplacementPickerSheet> {
  String _query = '';

  @override
  Widget build(BuildContext context) {
    final filtered = widget.apps.where((app) {
      if (_query.isEmpty) return true;
      final q = _query.toLowerCase();
      return app.appName.toLowerCase().contains(q) ||
          app.packageName.toLowerCase().contains(q);
    }).toList();

    return DraggableScrollableSheet(
      initialChildSize: 0.72,
      minChildSize: 0.45,
      maxChildSize: 0.92,
      expand: false,
      builder: (_, scrollController) {
        return Column(
          children: [
            const SizedBox(height: 12),
            Container(
              width: 40,
              height: 4,
              decoration: BoxDecoration(
                color: UnloopPalette.borderWarm,
                borderRadius: BorderRadius.circular(2),
              ),
            ),
            const Padding(
              padding: EdgeInsets.fromLTRB(20, 16, 20, 10),
              child: Align(
                alignment: Alignment.centerLeft,
                child: Text(
                  'Choose Productive Replacement App',
                  style: TextStyle(
                    fontSize: 18,
                    fontWeight: FontWeight.w800,
                    color: UnloopPalette.ink,
                  ),
                ),
              ),
            ),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 20),
              child: TextField(
                decoration: InputDecoration(
                  hintText: 'Search Kindle, Notion, Anki, PDF...',
                  prefixIcon: const Icon(Icons.search_rounded),
                  filled: true,
                  fillColor: UnloopPalette.canvas,
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(14),
                    borderSide: const BorderSide(color: UnloopPalette.border),
                  ),
                  enabledBorder: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(14),
                    borderSide: const BorderSide(color: UnloopPalette.border),
                  ),
                ),
                onChanged: (v) => setState(() => _query = v),
              ),
            ),
            const SizedBox(height: 10),
            Expanded(
              child: filtered.isEmpty
                  ? const Center(
                      child: Text(
                        'No matching apps found.',
                        style: TextStyle(color: UnloopPalette.muted),
                      ),
                    )
                  : ListView.builder(
                      controller: scrollController,
                      itemCount: filtered.length,
                      itemBuilder: (_, idx) {
                        final app = filtered[idx];
                        final selected = app.packageName == widget.selectedPkg;
                        return ListTile(
                          title: Text(
                            app.appName,
                            style: const TextStyle(fontWeight: FontWeight.w600),
                          ),
                          subtitle: Text(
                            app.packageName,
                            style: const TextStyle(
                              fontSize: 12,
                              color: UnloopPalette.muted,
                            ),
                          ),
                          trailing: selected
                              ? const Icon(
                                  Icons.check_circle_rounded,
                                  color: UnloopPalette.moss,
                                )
                              : null,
                          onTap: () => widget.onSelected(app),
                        );
                      },
                    ),
            ),
          ],
        );
      },
    );
  }
}
