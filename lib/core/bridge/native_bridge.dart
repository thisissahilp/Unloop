import 'package:flutter/services.dart';

class PermissionsStatus {
  const PermissionsStatus({
    required this.accessibility,
    required this.overlay,
    required this.usageStats,
    required this.batteryOptimization,
    required this.deviceAdmin,
  });

  factory PermissionsStatus.empty() => const PermissionsStatus(
        accessibility: false,
        overlay: false,
        usageStats: false,
        batteryOptimization: false,
        deviceAdmin: false,
      );

  factory PermissionsStatus.fromMap(Map<Object?, Object?> map) {
    return PermissionsStatus(
      accessibility: map['accessibility'] == true,
      overlay: map['overlay'] == true,
      usageStats: map['usageStats'] == true,
      batteryOptimization: map['batteryOptimization'] == true,
      deviceAdmin: map['deviceAdmin'] == true,
    );
  }

  final bool accessibility;
  final bool overlay;
  final bool usageStats;
  final bool batteryOptimization;
  final bool deviceAdmin;

  bool get allCoreGranted => accessibility && overlay && usageStats;
  bool get allRecommendedGranted =>
      allCoreGranted && batteryOptimization;
}

class ScrollGuardConfig {
  const ScrollGuardConfig({
    required this.enabledApps,
    required this.sessionCap,
    required this.dailyCap,
    required this.cooldownMinutes,
    required this.guiltFreeEnabled,
    required this.guiltFreeStartMinutes,
    required this.guiltFreeEndMinutes,
    required this.intentionalityPromptEnabled,
    required this.greyscaleDimmerEnabled,
    required this.replacementPackage,
    required this.replacementAppName,
    required this.strictModeEnabled,
    required this.strictCooldownMinutes,
    required this.strictPendingUnlockUntilMs,
    required this.hasPartnerPin,
  });

  factory ScrollGuardConfig.defaults() => const ScrollGuardConfig(
        enabledApps: {
          'com.instagram.android': true,
          'com.google.android.youtube': true,
          'com.snapchat.android': true,
          'browser_urls': true,
        },
        sessionCap: 5,
        dailyCap: 20,
        cooldownMinutes: 30,
        guiltFreeEnabled: false,
        guiltFreeStartMinutes: 1200,
        guiltFreeEndMinutes: 1230,
        intentionalityPromptEnabled: true,
        greyscaleDimmerEnabled: true,
        replacementPackage: '',
        replacementAppName: '',
        strictModeEnabled: false,
        strictCooldownMinutes: 15,
        strictPendingUnlockUntilMs: 0,
        hasPartnerPin: false,
      );

  factory ScrollGuardConfig.fromMap(Map<Object?, Object?> map) {
    final rawApps = map['enabledApps'] as Map<Object?, Object?>? ?? {};
    final apps = <String, bool>{};
    for (final entry in rawApps.entries) {
      if (entry.key is String && entry.value is bool) {
        final key = entry.key! as String;
        if (ScrollGuardConfig.defaults().enabledApps.containsKey(key)) {
          apps[key] = entry.value! as bool;
        }
      }
    }

    return ScrollGuardConfig(
      enabledApps: apps.isEmpty ? ScrollGuardConfig.defaults().enabledApps : apps,
      sessionCap: ((map['sessionCap'] as num?)?.toInt() ?? 5).clamp(5, 30),
      dailyCap: ((map['dailyCap'] as num?)?.toInt() ?? 20).clamp(5, 100),
      cooldownMinutes: (map['cooldownMinutes'] as num?)?.toInt() ?? 30,
      guiltFreeEnabled: map['guiltFreeEnabled'] == true,
      guiltFreeStartMinutes:
          (map['guiltFreeStartMinutes'] as num?)?.toInt() ?? 1200,
      guiltFreeEndMinutes:
          (map['guiltFreeEndMinutes'] as num?)?.toInt() ?? 1230,
      intentionalityPromptEnabled:
          map['intentionalityPromptEnabled'] != false,
      greyscaleDimmerEnabled: map['greyscaleDimmerEnabled'] != false,
      replacementPackage: map['replacementPackage'] as String? ?? '',
      replacementAppName: map['replacementAppName'] as String? ?? '',
      strictModeEnabled: map['strictModeEnabled'] == true,
      strictCooldownMinutes:
          (map['strictCooldownMinutes'] as num?)?.toInt() ?? 15,
      strictPendingUnlockUntilMs:
          (map['strictPendingUnlockUntilMs'] as num?)?.toInt() ?? 0,
      hasPartnerPin: map['hasPartnerPin'] == true,
    );
  }

  final Map<String, bool> enabledApps;
  final int sessionCap;
  final int dailyCap;
  final int cooldownMinutes;
  final bool guiltFreeEnabled;
  final int guiltFreeStartMinutes;
  final int guiltFreeEndMinutes;
  final bool intentionalityPromptEnabled;
  final bool greyscaleDimmerEnabled;
  final String replacementPackage;
  final String replacementAppName;
  final bool strictModeEnabled;
  final int strictCooldownMinutes;
  final int strictPendingUnlockUntilMs;
  final bool hasPartnerPin;
}

class DashboardStats {
  const DashboardStats({
    required this.focusScore,
    required this.sessionCount,
    required this.sessionCap,
    required this.dailyCount,
    required this.dailyCap,
    required this.reelsBlockedToday,
    required this.timeSavedSeconds,
    required this.isInCooldown,
    required this.cooldownRemainingSeconds,
    required this.isDailyLocked,
    required this.isGuiltFreeActive,
    required this.isGreyscaleActive,
    required this.shortVideoMinutesToday,
    required this.productiveMinutesToday,
    required this.milestone10Reached,
    required this.milestone20Reached,
    required this.minStopThreshold,
    required this.lastUpdatedMs,
  });

  factory DashboardStats.empty() => const DashboardStats(
        focusScore: 100,
        sessionCount: 0,
        sessionCap: 5,
        dailyCount: 0,
        dailyCap: 20,
        reelsBlockedToday: 0,
        timeSavedSeconds: 0,
        isInCooldown: false,
        cooldownRemainingSeconds: 0,
        isDailyLocked: false,
        isGuiltFreeActive: false,
        isGreyscaleActive: false,
        shortVideoMinutesToday: 0,
        productiveMinutesToday: 0,
        milestone10Reached: false,
        milestone20Reached: false,
        minStopThreshold: 5,
        lastUpdatedMs: 0,
      );

  factory DashboardStats.fromMap(Map<Object?, Object?> map) {
    final dailyCount = (map['dailyCount'] as num?)?.toInt() ?? 0;
    return DashboardStats(
      focusScore: (map['focusScore'] as num?)?.toInt() ?? 100,
      sessionCount: (map['sessionCount'] as num?)?.toInt() ?? 0,
      sessionCap: ((map['sessionCap'] as num?)?.toInt() ?? 5).clamp(5, 30),
      dailyCount: dailyCount,
      dailyCap: ((map['dailyCap'] as num?)?.toInt() ?? 20).clamp(5, 100),
      reelsBlockedToday: (map['reelsBlockedToday'] as num?)?.toInt() ?? 0,
      timeSavedSeconds: (map['timeSavedSeconds'] as num?)?.toInt() ?? 0,
      isInCooldown: map['isInCooldown'] == true,
      cooldownRemainingSeconds:
          (map['cooldownRemainingSeconds'] as num?)?.toInt() ?? 0,
      isDailyLocked: map['isDailyLocked'] == true,
      isGuiltFreeActive: map['isGuiltFreeActive'] == true,
      isGreyscaleActive: map['isGreyscaleActive'] == true,
      shortVideoMinutesToday:
          (map['shortVideoMinutesToday'] as num?)?.toInt() ?? 0,
      productiveMinutesToday:
          (map['productiveMinutesToday'] as num?)?.toInt() ?? 0,
      milestone10Reached:
          map['milestone10Reached'] == true || dailyCount >= 10,
      milestone20Reached:
          map['milestone20Reached'] == true || dailyCount >= 20,
      minStopThreshold: (map['minStopThreshold'] as num?)?.toInt() ?? 5,
      lastUpdatedMs: (map['lastUpdatedMs'] as num?)?.toInt() ?? 0,
    );
  }

  final int focusScore;
  final int sessionCount;
  final int sessionCap;
  final int dailyCount;
  final int dailyCap;
  final int reelsBlockedToday;
  final int timeSavedSeconds;
  final bool isInCooldown;
  final int cooldownRemainingSeconds;
  final bool isDailyLocked;
  final bool isGuiltFreeActive;
  final bool isGreyscaleActive;
  final int shortVideoMinutesToday;
  final int productiveMinutesToday;
  final bool milestone10Reached;
  final bool milestone20Reached;
  final int minStopThreshold;
  final int lastUpdatedMs;
}

class InstalledAppInfo {
  const InstalledAppInfo({
    required this.packageName,
    required this.appName,
  });

  factory InstalledAppInfo.fromMap(Map<Object?, Object?> map) {
    return InstalledAppInfo(
      packageName: map['packageName'] as String? ?? '',
      appName: map['appName'] as String? ?? '',
    );
  }

  final String packageName;
  final String appName;
}

class StrictUnlockStatus {
  const StrictUnlockStatus({
    required this.isUnlocked,
    required this.unlockRemainingSeconds,
    required this.pendingUntilMs,
    required this.pendingRemainingSeconds,
  });

  factory StrictUnlockStatus.locked() => const StrictUnlockStatus(
        isUnlocked: false,
        unlockRemainingSeconds: 0,
        pendingUntilMs: 0,
        pendingRemainingSeconds: 0,
      );

  factory StrictUnlockStatus.fromMap(Map<Object?, Object?> map) {
    return StrictUnlockStatus(
      isUnlocked: map['isUnlocked'] == true,
      unlockRemainingSeconds:
          (map['unlockRemainingSeconds'] as num?)?.toInt() ?? 0,
      pendingUntilMs: (map['pendingUntilMs'] as num?)?.toInt() ?? 0,
      pendingRemainingSeconds:
          (map['pendingRemainingSeconds'] as num?)?.toInt() ?? 0,
    );
  }

  final bool isUnlocked;
  final int unlockRemainingSeconds;
  final int pendingUntilMs;
  final int pendingRemainingSeconds;
}

class StrictTimerResult {
  const StrictTimerResult({
    required this.unlocked,
    required this.pendingUntilMs,
    required this.remainingSeconds,
  });

  factory StrictTimerResult.fromMap(Map<Object?, Object?> map) {
    return StrictTimerResult(
      unlocked: map['unlocked'] == true,
      pendingUntilMs: (map['pendingUntilMs'] as num?)?.toInt() ?? 0,
      remainingSeconds: (map['remainingSeconds'] as num?)?.toInt() ?? 0,
    );
  }

  final bool unlocked;
  final int pendingUntilMs;
  final int remainingSeconds;
}

class NativeBridge {
  NativeBridge._();

  static const MethodChannel _methodChannel =
      MethodChannel('com.example.scroll_guard/native');
  static const EventChannel _eventChannel =
      EventChannel('com.example.scroll_guard/events');

  static const String strictUnlockPhrase =
      'I choose intentional focus over mindless scrolling';

  static Stream<DashboardStats> get statsStream {
    return _eventChannel.receiveBroadcastStream().map((event) {
      if (event is Map<Object?, Object?>) {
        return DashboardStats.fromMap(event);
      }
      return DashboardStats.empty();
    });
  }

  static Future<PermissionsStatus> getPermissionsStatus() async {
    final result = await _methodChannel
        .invokeMethod<Map<Object?, Object?>>('getPermissionsStatus');
    return result != null
        ? PermissionsStatus.fromMap(result)
        : PermissionsStatus.empty();
  }

  static Future<bool> openPermissionSettings(String type) async {
    final ok = await _methodChannel.invokeMethod<bool>(
      'openPermissionSettings',
      {'type': type},
    );
    return ok ?? false;
  }

  static Future<bool> openAccessibilitySettings() =>
      openPermissionSettings('accessibility');

  static Future<bool> disableDeviceAdmin() async {
    final ok = await _methodChannel.invokeMethod<bool>('disableDeviceAdmin');
    return ok ?? false;
  }

  static Future<ScrollGuardConfig> getConfig() async {
    final result =
        await _methodChannel.invokeMethod<Map<Object?, Object?>>('getConfig');
    return result != null
        ? ScrollGuardConfig.fromMap(result)
        : ScrollGuardConfig.defaults();
  }

  static Future<bool> updateConfig(Map<String, dynamic> updates) async {
    final sanitized = Map<String, dynamic>.from(updates);
    if (sanitized['sessionCap'] is num) {
      sanitized['sessionCap'] =
          (sanitized['sessionCap'] as num).round().clamp(5, 30);
    }
    if (sanitized['dailyCap'] is num) {
      sanitized['dailyCap'] =
          (sanitized['dailyCap'] as num).round().clamp(5, 100);
    }
    final ok =
        await _methodChannel.invokeMethod<bool>('updateConfig', sanitized);
    return ok ?? false;
  }

  static Future<DashboardStats> getDashboardStats() async {
    final result = await _methodChannel
        .invokeMethod<Map<Object?, Object?>>('getDashboardStats');
    return result != null
        ? DashboardStats.fromMap(result)
        : DashboardStats.empty();
  }

  static Future<List<InstalledAppInfo>> getInstalledReplacementApps() async {
    final result = await _methodChannel
        .invokeMethod<List<Object?>>('getInstalledReplacementApps');
    if (result == null) return const [];
    return result
        .whereType<Map<Object?, Object?>>()
        .map(InstalledAppInfo.fromMap)
        .toList();
  }

  static Future<bool> launchReplacementApp([String? packageName]) async {
    final ok = await _methodChannel.invokeMethod<bool>(
      'launchReplacementApp',
      {'packageName': packageName},
    );
    return ok ?? false;
  }

  static Future<bool> setPartnerPin({
    required String pin,
    String? currentPin,
  }) async {
    final ok = await _methodChannel.invokeMethod<bool>(
      'setPartnerPin',
      {
        'pin': pin,
        'currentPin': currentPin,
      },
    );
    return ok ?? false;
  }

  static Future<bool> verifyPartnerPin(String pin) async {
    final ok = await _methodChannel.invokeMethod<bool>(
      'verifyPartnerPin',
      {'pin': pin},
    );
    return ok ?? false;
  }

  static Future<StrictTimerResult> requestStrictUnlockWithTimer() async {
    final result = await _methodChannel
        .invokeMethod<Map<Object?, Object?>>('requestStrictUnlockWithTimer');
    return result != null
        ? StrictTimerResult.fromMap(result)
        : const StrictTimerResult(
            unlocked: false,
            pendingUntilMs: 0,
            remainingSeconds: 0,
          );
  }

  static Future<bool> unlockStrictWithPhrase(String phrase) async {
    final ok = await _methodChannel.invokeMethod<bool>(
      'unlockStrictWithPhrase',
      {'phrase': phrase},
    );
    return ok ?? false;
  }

  static Future<StrictUnlockStatus> getStrictUnlockStatus() async {
    final result = await _methodChannel
        .invokeMethod<Map<Object?, Object?>>('getStrictUnlockStatus');
    return result != null
        ? StrictUnlockStatus.fromMap(result)
        : StrictUnlockStatus.locked();
  }
}
