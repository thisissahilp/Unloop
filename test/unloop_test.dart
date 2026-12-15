import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:unloop/core/bridge/native_bridge.dart';
import 'package:unloop/core/widgets/brand_app_icon.dart';
import 'package:unloop/features/dashboard/dashboard_screen.dart';
import 'package:unloop/features/rules/feed_rules_screen.dart';
import 'package:unloop/features/rules/schedule_window_screen.dart';
import 'package:unloop/features/strict_mode/strict_mode_screen.dart';
import 'package:unloop/main.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const methodChannel = MethodChannel('com.example.scroll_guard/native');

  late Map<String, dynamic> mockConfig;
  late Map<String, dynamic> mockStats;
  late Map<String, bool> mockPermissions;
  late List<MethodCall> methodCalls;

  setUp(() {
    methodCalls = [];
    mockPermissions = {
      'accessibility': false,
      'overlay': true,
      'usageStats': true,
      'batteryOptimization': false,
      'deviceAdmin': false,
    };
    mockConfig = {
      'enabledApps': {
        'com.instagram.android': true,
        'com.google.android.youtube': true,
        'com.snapchat.android': true,
        'browser_urls': true,
      },
      'sessionCap': 5,
      'dailyCap': 20,
      'cooldownMinutes': 30,
      'guiltFreeEnabled': false,
      'guiltFreeStartMinutes': 1200,
      'guiltFreeEndMinutes': 1230,
      'intentionalityPromptEnabled': true,
      'greyscaleDimmerEnabled': true,
      'replacementPackage': 'com.amazon.kindle',
      'replacementAppName': 'Kindle',
      'strictModeEnabled': false,
      'strictCooldownMinutes': 15,
      'strictPendingUnlockUntilMs': 0,
      'hasPartnerPin': false,
    };
    mockStats = {
      'focusScore': 88,
      'sessionCount': 2,
      'sessionCap': 5,
      'dailyCount': 12,
      'dailyCap': 20,
      'reelsBlockedToday': 4,
      'timeSavedSeconds': 245,
      'isInCooldown': false,
      'cooldownRemainingSeconds': 0,
      'isDailyLocked': false,
      'isGuiltFreeActive': false,
      'isGreyscaleActive': false,
      'shortVideoMinutesToday': 9,
      'productiveMinutesToday': 22,
      'milestone10Reached': true,
      'milestone20Reached': false,
      'minStopThreshold': 5,
      'lastUpdatedMs': 1700000000000,
    };

    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(methodChannel, (MethodCall call) async {
      methodCalls.add(call);
      switch (call.method) {
        case 'getPermissionsStatus':
          return mockPermissions;
        case 'openPermissionSettings':
          return true;
        case 'getConfig':
          return mockConfig;
        case 'updateConfig':
          final args = Map<String, dynamic>.from(call.arguments as Map);
          if (mockConfig['strictModeEnabled'] == true &&
              args['strictModeEnabled'] == false) {
            return false;
          }
          mockConfig.addAll(args);
          return true;
        case 'getDashboardStats':
          return mockStats;
        case 'getStrictUnlockStatus':
          return {
            'isUnlocked': false,
            'unlockRemainingSeconds': 0,
            'pendingUntilMs': 0,
            'pendingRemainingSeconds': 0,
          };
        case 'getInstalledReplacementApps':
          return [
            {'packageName': 'com.amazon.kindle', 'appName': 'Kindle'},
            {'packageName': 'notion.id', 'appName': 'Notion'},
          ];
        default:
          return true;
      }
    });
  });

  tearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(methodChannel, null);
  });

  test('Strict unlock phrase is 50 chars and caps clamp to >= 5 across bridge',
      () async {
    expect(NativeBridge.strictUnlockPhrase.length, 50);
    expect(
      NativeBridge.strictUnlockPhrase,
      'I choose intentional focus over mindless scrolling',
    );

    final parsed = ScrollGuardConfig.fromMap({
      'sessionCap': 1,
      'dailyCap': 2,
      'enabledApps': {
        'com.instagram.android': true,
        'in.mohalla.video': true,
      },
    });
    expect(parsed.sessionCap, 5);
    expect(parsed.dailyCap, 5);
    expect(parsed.enabledApps.containsKey('in.mohalla.video'), isFalse);

    await NativeBridge.updateConfig({'sessionCap': 2, 'dailyCap': 3});
    var updateCall =
        methodCalls.lastWhere((c) => c.method == 'updateConfig');
    var sentArgs = Map<String, dynamic>.from(updateCall.arguments as Map);
    expect(sentArgs['sessionCap'], 5);
    expect(sentArgs['dailyCap'], 5);

    final highParsed = ScrollGuardConfig.fromMap({
      'dailyCap': 250,
    });
    expect(highParsed.dailyCap, 250);

    final overParsed = ScrollGuardConfig.fromMap({
      'dailyCap': 450,
    });
    expect(overParsed.dailyCap, 300);

    await NativeBridge.updateConfig({'dailyCap': 300});
    updateCall = methodCalls.lastWhere((c) => c.method == 'updateConfig');
    sentArgs = Map<String, dynamic>.from(updateCall.arguments as Map);
    expect(sentArgs['dailyCap'], 300);

    await NativeBridge.updateConfig({'dailyCap': 450});
    updateCall = methodCalls.lastWhere((c) => c.method == 'updateConfig');
    sentArgs = Map<String, dynamic>.from(updateCall.arguments as Map);
    expect(sentArgs['dailyCap'], 300);
  });

  testWidgets(
      'UnloopApp renders Warm Editorial UI, 10/20 milestones, narrowed feeds, Payment Pause, and min-5 caps',
      (WidgetTester tester) async {
    await tester.pumpWidget(const UnloopApp());
    // Pump initial async bridge hydration without waiting for repeating breath loop.
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 450));

    expect(find.text('Unloop'), findsOneWidget);
    expect(find.text('12'), findsOneWidget);
    expect(find.text('/ 20'), findsOneWidget);
    expect(find.text('5 min floor'), findsOneWidget);
    expect(find.text('10 reels'), findsOneWidget);
    expect(find.text('20 reels'), findsOneWidget);
    expect(find.text('Finish Setup to Activate Shield'), findsOneWidget);

    await tester.scrollUntilVisible(
      find.text('Open Kindle'),
      200,
      scrollable: find.descendant(
        of: find.byType(DashboardScreen),
        matching: find.byType(Scrollable),
      ),
    );
    expect(find.text('Open Kindle'), findsOneWidget);

    // Navigate to Feed Scope tab — verify Moj/Josh/ShareChat removed + Payment Pause works
    await tester.tap(find.text('Feeds'));
    await tester.pumpAndSettle();
    expect(find.text('Feed Scope'), findsOneWidget);
    expect(find.byType(BrandAppIcon), findsNWidgets(4));
    expect(find.text('Instagram Reels'), findsOneWidget);
    expect(find.text('YouTube Shorts'), findsOneWidget);
    expect(find.text('Snapchat Spotlight'), findsOneWidget);
    expect(find.text('Browser (/reels, /shorts)'), findsOneWidget);
    expect(find.text('Moj'), findsNothing);
    expect(find.text('Josh'), findsNothing);
    expect(find.text('ShareChat'), findsNothing);

    await tester.scrollUntilVisible(
      find.text('ACTIVE REPLACEMENT APP'),
      200,
      scrollable: find.descendant(
        of: find.byType(FeedRulesScreen),
        matching: find.byType(Scrollable),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Payment Safe Mode'), findsOneWidget);
    await tester.tap(find.text('Pause for Payment'));
    await tester.pumpAndSettle();

    final a11yCalls = methodCalls.where(
      (c) =>
          c.method == 'openPermissionSettings' &&
          (c.arguments as Map)['type'] == 'accessibility',
    );
    expect(a11yCalls.length, 1);

    // Navigate to Caps & Rhythm tab — verify min-5 floor
    await tester.tap(find.text('Schedule'));
    await tester.pumpAndSettle();
    expect(find.text('Caps & Rhythm'), findsOneWidget);
    expect(find.text('Session Limit: 5 Reels'), findsOneWidget);
    expect(find.text('5\nMinimum floor'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Unloop Break'),
      200,
      scrollable: find.descendant(
        of: find.byType(ScheduleWindowScreen),
        matching: find.byType(Scrollable),
      ),
    );
    expect(find.text('Unloop Break'), findsOneWidget);

    // Navigate to Strict Mode tab and toggle Strict Mode ON
    await tester.tap(find.text('Strict'));
    await tester.pumpAndSettle();
    expect(find.text('STRICT MODE: OFF'), findsOneWidget);

    await tester.tap(
      find.descendant(
        of: find.byType(StrictModeScreen),
        matching: find.byType(Switch),
      ).first,
    );
    await tester.pumpAndSettle();
    expect(mockConfig['strictModeEnabled'], isTrue);
    expect(find.text('STRICT MODE: LOCKED'), findsOneWidget);

    await tester.scrollUntilVisible(
      find.text('PERMISSIONS CHECKLIST'),
      200,
      scrollable: find
          .descendant(
            of: find.byType(StrictModeScreen),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    expect(find.text('PERMISSIONS CHECKLIST'), findsOneWidget);
  });
}
