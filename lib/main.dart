import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'core/storage/local_prefs.dart';
import 'core/theme/unloop_palette.dart';
import 'features/dashboard/dashboard_screen.dart';
import 'features/onboarding/permissions_wizard_screen.dart';
import 'features/rules/feed_rules_screen.dart';
import 'features/rules/schedule_window_screen.dart';
import 'features/strict_mode/strict_mode_screen.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.dark,
    ),
  );
  runApp(const UnloopApp());
}

class UnloopApp extends StatefulWidget {
  const UnloopApp({super.key});

  @override
  State<UnloopApp> createState() => _UnloopAppState();
}

class _UnloopAppState extends State<UnloopApp> with WidgetsBindingObserver {
  final LocalPrefs _prefs = LocalPrefs();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _prefs.initialize();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _prefs.refreshAll();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _prefs.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Unloop',
      debugShowCheckedModeBanner: false,
      themeMode: ThemeMode.light,
      theme: ThemeData(
        useMaterial3: true,
        brightness: Brightness.light,
        scaffoldBackgroundColor: UnloopPalette.canvas,
        colorScheme: const ColorScheme.light(
          primary: UnloopPalette.coral,
          secondary: UnloopPalette.moss,
          tertiary: UnloopPalette.amber,
          surface: UnloopPalette.card,
          onSurface: UnloopPalette.ink,
          onPrimary: Colors.white,
        ),
        cardTheme: CardThemeData(
          color: UnloopPalette.card,
          elevation: 0,
          margin: EdgeInsets.zero,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(22),
            side: const BorderSide(color: UnloopPalette.border),
          ),
        ),
        dividerTheme: const DividerThemeData(
          color: UnloopPalette.border,
          thickness: 1,
        ),
        sliderTheme: SliderThemeData(
          activeTrackColor: UnloopPalette.ink,
          inactiveTrackColor: UnloopPalette.borderWarm,
          thumbColor: UnloopPalette.ink,
          overlayColor: UnloopPalette.coral.withValues(alpha: 0.12),
          valueIndicatorColor: UnloopPalette.ink,
          valueIndicatorTextStyle: const TextStyle(
            color: Colors.white,
            fontWeight: FontWeight.w700,
          ),
        ),
        switchTheme: SwitchThemeData(
          thumbColor: WidgetStateProperty.resolveWith((states) {
            return Colors.white;
          }),
          trackColor: WidgetStateProperty.resolveWith((states) {
            return states.contains(WidgetState.selected)
                ? UnloopPalette.coral
                : UnloopPalette.borderWarm;
          }),
          trackOutlineColor: WidgetStateProperty.all(Colors.transparent),
        ),
        appBarTheme: const AppBarTheme(
          backgroundColor: UnloopPalette.canvas,
          foregroundColor: UnloopPalette.ink,
          elevation: 0,
          scrolledUnderElevation: 0,
          centerTitle: false,
          titleTextStyle: TextStyle(
            fontSize: 22,
            fontWeight: FontWeight.w800,
            color: UnloopPalette.ink,
            letterSpacing: -0.4,
          ),
        ),
        snackBarTheme: SnackBarThemeData(
          backgroundColor: UnloopPalette.ink,
          contentTextStyle: const TextStyle(color: Colors.white),
          behavior: SnackBarBehavior.floating,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
          ),
        ),
        navigationBarTheme: NavigationBarThemeData(
          backgroundColor: UnloopPalette.cardTint,
          surfaceTintColor: Colors.transparent,
          indicatorColor: UnloopPalette.ink,
          labelTextStyle: WidgetStateProperty.resolveWith((states) {
            final selected = states.contains(WidgetState.selected);
            return TextStyle(
              fontSize: 12,
              fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
              color: selected ? UnloopPalette.ink : UnloopPalette.muted,
            );
          }),
          iconTheme: WidgetStateProperty.resolveWith((states) {
            final selected = states.contains(WidgetState.selected);
            return IconThemeData(
              color: selected ? Colors.white : UnloopPalette.muted,
            );
          }),
        ),
      ),
      routes: {
        '/': (_) => _HomeShell(prefs: _prefs),
        '/permissions': (_) => PermissionsWizardScreen(prefs: _prefs),
      },
      initialRoute: '/',
    );
  }
}

class _HomeShell extends StatefulWidget {
  const _HomeShell({required this.prefs});

  final LocalPrefs prefs;

  @override
  State<_HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<_HomeShell> {
  int _selectedIndex = 0;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: widget.prefs,
      builder: (context, _) {
        final Widget currentScreen = switch (_selectedIndex) {
          0 => DashboardScreen(
              key: const ValueKey('tab_timer'),
              prefs: widget.prefs,
              onOpenPermissions: () =>
                  Navigator.of(context).pushNamed('/permissions'),
              onOpenRules: () => setState(() => _selectedIndex = 1),
            ),
          1 => FeedRulesScreen(
              key: const ValueKey('tab_feeds'),
              prefs: widget.prefs,
            ),
          2 => ScheduleWindowScreen(
              key: const ValueKey('tab_schedule'),
              prefs: widget.prefs,
            ),
          _ => StrictModeScreen(
              key: const ValueKey('tab_strict'),
              prefs: widget.prefs,
            ),
        };

        return Scaffold(
          body: Container(
            decoration: const BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                colors: [
                  UnloopPalette.canvas,
                  UnloopPalette.canvasWarm,
                ],
              ),
            ),
            child: SafeArea(
              child: AnimatedSwitcher(
                duration: const Duration(milliseconds: 260),
                switchInCurve: Curves.easeOutCubic,
                switchOutCurve: Curves.easeInCubic,
                transitionBuilder: (child, animation) =>
                    FadeTransition(opacity: animation, child: child),
                child: currentScreen,
              ),
            ),
          ),
          bottomNavigationBar: Container(
            decoration: const BoxDecoration(
              border: Border(
                top: BorderSide(color: UnloopPalette.border),
              ),
            ),
            child: NavigationBar(
              selectedIndex: _selectedIndex,
              onDestinationSelected: (idx) =>
                  setState(() => _selectedIndex = idx),
              destinations: const [
                NavigationDestination(
                  icon: Icon(Icons.timer_outlined),
                  selectedIcon: Icon(Icons.timer_rounded),
                  label: 'Timer',
                ),
                NavigationDestination(
                  icon: Icon(Icons.tune_outlined),
                  selectedIcon: Icon(Icons.tune_rounded),
                  label: 'Feeds',
                ),
                NavigationDestination(
                  icon: Icon(Icons.calendar_today_outlined),
                  selectedIcon: Icon(Icons.calendar_today_rounded),
                  label: 'Schedule',
                ),
                NavigationDestination(
                  icon: Icon(Icons.shield_outlined),
                  selectedIcon: Icon(Icons.shield_rounded),
                  label: 'Strict',
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}
