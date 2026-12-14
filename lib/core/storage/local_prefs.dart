import 'dart:async';
import 'package:flutter/foundation.dart';

import '../bridge/native_bridge.dart';

/// Reactive UI mirror of the native Android SharedPreferences config & live stats.
class LocalPrefs extends ChangeNotifier {
  ScrollGuardConfig config = ScrollGuardConfig.defaults();
  PermissionsStatus permissions = PermissionsStatus.empty();
  DashboardStats stats = DashboardStats.empty();
  StrictUnlockStatus strictUnlockStatus = StrictUnlockStatus.locked();

  bool isLoading = true;
  StreamSubscription<DashboardStats>? _statsSubscription;

  Future<void> initialize() async {
    await refreshAll();
    _statsSubscription?.cancel();
    _statsSubscription = NativeBridge.statsStream.listen((liveStats) {
      stats = liveStats;
      notifyListeners();
    }, onError: (_) {});
    isLoading = false;
    notifyListeners();
  }

  Future<void> refreshAll() async {
    final results = await Future.wait<dynamic>([
      NativeBridge.getConfig(),
      NativeBridge.getPermissionsStatus(),
      NativeBridge.getDashboardStats(),
      NativeBridge.getStrictUnlockStatus(),
    ]);
    config = results[0] as ScrollGuardConfig;
    permissions = results[1] as PermissionsStatus;
    stats = results[2] as DashboardStats;
    strictUnlockStatus = results[3] as StrictUnlockStatus;
    notifyListeners();
  }

  Future<void> refreshPermissions() async {
    permissions = await NativeBridge.getPermissionsStatus();
    notifyListeners();
  }

  Future<void> refreshStrictStatus() async {
    strictUnlockStatus = await NativeBridge.getStrictUnlockStatus();
    config = await NativeBridge.getConfig();
    notifyListeners();
  }

  Future<bool> updateConfig(Map<String, dynamic> updates) async {
    final ok = await NativeBridge.updateConfig(updates);
    if (ok) {
      config = await NativeBridge.getConfig();
      stats = await NativeBridge.getDashboardStats();
      strictUnlockStatus = await NativeBridge.getStrictUnlockStatus();
      notifyListeners();
    }
    return ok;
  }

  @override
  void dispose() {
    _statsSubscription?.cancel();
    super.dispose();
  }
}
