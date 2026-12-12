import 'dart:convert';
import 'package:flutter/services.dart';

class ResetTask {
  final int id;
  final String appName;
  final String packageName;
  final int resetHour;
  final int resetMinute;
  final bool isCompleted;
  final int lastCompletedTimestamp;
  final Uint8List? iconBytes;

  ResetTask({
    required this.id,
    required this.appName,
    required this.packageName,
    required this.resetHour,
    required this.resetMinute,
    required this.isCompleted,
    required this.lastCompletedTimestamp,
    this.iconBytes,
  });

  factory ResetTask.fromMap(Map<dynamic, dynamic> m) {
    final b64 = m['iconBase64'] as String?;
    Uint8List? bytes;
    if (b64 != null && b64.isNotEmpty) {
      try {
        bytes = base64Decode(b64);
      } catch (_) {}
    }
    return ResetTask(
      id: (m['id'] as num?)?.toInt() ?? 0,
      appName: (m['appName'] as String?) ?? '',
      packageName: (m['packageName'] as String?) ?? '',
      resetHour: (m['resetHour'] as num?)?.toInt() ?? 0,
      resetMinute: (m['resetMinute'] as num?)?.toInt() ?? 0,
      isCompleted: (m['isCompleted'] as bool?) ?? false,
      lastCompletedTimestamp: (m['lastCompletedTimestamp'] as num?)?.toInt() ?? 0,
      iconBytes: bytes,
    );
  }

  int get minutesUntilReset {
    final now = DateTime.now();
    final curTotal = now.hour * 60 + now.minute;
    final resTotal = resetHour * 60 + resetMinute;
    if (resTotal > curTotal) {
      return resTotal - curTotal;
    }
    return (24 * 60 - curTotal) + resTotal;
  }

  String get formattedResetTime {
    final isPm = resetHour >= 12;
    final h12 = resetHour % 12 == 0 ? 12 : resetHour % 12;
    final hStr = h12.toString().padLeft(2, '0');
    final mStr = resetMinute.toString().padLeft(2, '0');
    return '$hStr:$mStr ${isPm ? 'PM' : 'AM'}';
  }

  String get urgencyLabel {
    if (isCompleted) return 'Done ✓';
    final mins = minutesUntilReset;
    final hrs = mins ~/ 60;
    final rem = mins % 60;
    if (hrs > 0) return '${hrs}h left';
    final rounded = ((rem + 5) ~/ 10) * 10;
    if (rounded == 60) return '1h left';
    if (rounded == 0) return '<10m left';
    return '${rounded}m left';
  }
}

class InstalledAppInfo {
  final String name;
  final String packageName;
  final Uint8List? iconBytes;

  InstalledAppInfo({
    required this.name,
    required this.packageName,
    this.iconBytes,
  });

  factory InstalledAppInfo.fromMap(Map<dynamic, dynamic> m) {
    final b64 = m['iconBase64'] as String?;
    Uint8List? bytes;
    if (b64 != null && b64.isNotEmpty) {
      try {
        bytes = base64Decode(b64);
      } catch (_) {}
    }
    return InstalledAppInfo(
      name: (m['name'] as String?) ?? '',
      packageName: (m['packageName'] as String?) ?? '',
      iconBytes: bytes,
    );
  }
}

class RestTimerState {
  final bool isRunning;
  final bool isPaused;
  final int targetEpochMs;
  final int totalDurationMs;
  final int remainingMs;

  const RestTimerState({
    this.isRunning = false,
    this.isPaused = false,
    this.targetEpochMs = 0,
    this.totalDurationMs = 0,
    this.remainingMs = 0,
  });

  factory RestTimerState.fromMap(Map<dynamic, dynamic> m) {
    return RestTimerState(
      isRunning: (m['isRunning'] as bool?) ?? false,
      isPaused: (m['isPaused'] as bool?) ?? false,
      targetEpochMs: (m['targetEpochMs'] as num?)?.toInt() ?? 0,
      totalDurationMs: (m['totalDurationMs'] as num?)?.toInt() ?? 0,
      remainingMs: (m['remainingMs'] as num?)?.toInt() ?? 0,
    );
  }
}

class RestSettings {
  final int alertCountdownSeconds;
  final int extendMinutes;
  final bool enableDndOnSleep;
  final bool pauseMediaOnSleep;

  const RestSettings({
    this.alertCountdownSeconds = 30,
    this.extendMinutes = 10,
    this.enableDndOnSleep = true,
    this.pauseMediaOnSleep = true,
  });

  factory RestSettings.fromMap(Map<dynamic, dynamic> m) {
    return RestSettings(
      alertCountdownSeconds: (m['alertCountdownSeconds'] as num?)?.toInt() ?? 30,
      extendMinutes: (m['extendMinutes'] as num?)?.toInt() ?? 10,
      enableDndOnSleep: (m['enableDndOnSleep'] as bool?) ?? true,
      pauseMediaOnSleep: (m['pauseMediaOnSleep'] as bool?) ?? true,
    );
  }

  RestSettings copyWith({
    int? alertCountdownSeconds,
    int? extendMinutes,
    bool? enableDndOnSleep,
    bool? pauseMediaOnSleep,
  }) {
    return RestSettings(
      alertCountdownSeconds: alertCountdownSeconds ?? this.alertCountdownSeconds,
      extendMinutes: extendMinutes ?? this.extendMinutes,
      enableDndOnSleep: enableDndOnSleep ?? this.enableDndOnSleep,
      pauseMediaOnSleep: pauseMediaOnSleep ?? this.pauseMediaOnSleep,
    );
  }
}

class PermissionsStatus {
  final bool notifications;
  final bool exactAlarms;
  final bool overlay;
  final bool deviceAdmin;
  final bool dndAccess;

  const PermissionsStatus({
    this.notifications = false,
    this.exactAlarms = false,
    this.overlay = false,
    this.deviceAdmin = false,
    this.dndAccess = false,
  });

  factory PermissionsStatus.fromMap(Map<dynamic, dynamic> m) {
    return PermissionsStatus(
      notifications: (m['notifications'] as bool?) ?? false,
      exactAlarms: (m['exactAlarms'] as bool?) ?? false,
      overlay: (m['overlay'] as bool?) ?? false,
      deviceAdmin: (m['deviceAdmin'] as bool?) ?? false,
      dndAccess: (m['dndAccess'] as bool?) ?? false,
    );
  }

  bool get restTimerReady => overlay && deviceAdmin;
}

class NativeBridge {
  static const _channel = MethodChannel('com.tw1st.iz_time/native');

  static Future<List<ResetTask>> getTasks() async {
    final res = await _channel.invokeMethod<List<dynamic>>('getTasks');
    if (res == null) return [];
    return res.map((e) => ResetTask.fromMap(e as Map<dynamic, dynamic>)).toList();
  }

  static Future<void> addTask({
    required String appName,
    required String packageName,
    required int resetHour,
    required int resetMinute,
  }) async {
    await _channel.invokeMethod('addTask', {
      'appName': appName,
      'packageName': packageName,
      'resetHour': resetHour,
      'resetMinute': resetMinute,
    });
  }

  static Future<void> updateTask({
    required int id,
    required String appName,
    required String packageName,
    required int resetHour,
    required int resetMinute,
  }) async {
    await _channel.invokeMethod('updateTask', {
      'id': id,
      'appName': appName,
      'packageName': packageName,
      'resetHour': resetHour,
      'resetMinute': resetMinute,
    });
  }

  static Future<void> toggleTask(int id) async {
    await _channel.invokeMethod('toggleTask', {'id': id});
  }

  static Future<void> deleteTask(int id) async {
    await _channel.invokeMethod('deleteTask', {'id': id});
  }

  static Future<void> refreshWidget() async {
    await _channel.invokeMethod('refreshWidget');
  }

  static Future<List<InstalledAppInfo>> getInstalledApps() async {
    final res = await _channel.invokeMethod<List<dynamic>>('getInstalledApps');
    if (res == null) return [];
    return res.map((e) => InstalledAppInfo.fromMap(e as Map<dynamic, dynamic>)).toList();
  }

  static Future<void> startRestTimer(int durationMs) async {
    await _channel.invokeMethod('startRestTimer', {'durationMs': durationMs});
  }

  static Future<void> pauseRestTimer() async {
    await _channel.invokeMethod('pauseRestTimer');
  }

  static Future<void> resumeRestTimer() async {
    await _channel.invokeMethod('resumeRestTimer');
  }

  static Future<void> cancelRestTimer() async {
    await _channel.invokeMethod('cancelRestTimer');
  }

  static Future<RestTimerState> getRestTimerState() async {
    final res = await _channel.invokeMethod<Map<dynamic, dynamic>>('getRestTimerState');
    if (res == null) return const RestTimerState();
    return RestTimerState.fromMap(res);
  }

  static Future<void> previewSleepAlert() async {
    await _channel.invokeMethod('previewSleepAlert');
  }

  static Future<RestSettings> getSettings() async {
    final res = await _channel.invokeMethod<Map<dynamic, dynamic>>('getSettings');
    if (res == null) return const RestSettings();
    return RestSettings.fromMap(res);
  }

  static Future<RestSettings> saveSettings(RestSettings settings) async {
    final res = await _channel.invokeMethod<Map<dynamic, dynamic>>('saveSettings', {
      'alertCountdownSeconds': settings.alertCountdownSeconds,
      'extendMinutes': settings.extendMinutes,
      'enableDndOnSleep': settings.enableDndOnSleep,
      'pauseMediaOnSleep': settings.pauseMediaOnSleep,
    });
    if (res == null) return settings;
    return RestSettings.fromMap(res);
  }

  static Future<PermissionsStatus> getPermissionsStatus() async {
    final res = await _channel.invokeMethod<Map<dynamic, dynamic>>('getPermissionsStatus');
    if (res == null) return const PermissionsStatus();
    return PermissionsStatus.fromMap(res);
  }

  static Future<void> requestNotificationPermission() =>
      _channel.invokeMethod('requestNotificationPermission');
  static Future<void> requestExactAlarmPermission() =>
      _channel.invokeMethod('requestExactAlarmPermission');
  static Future<void> requestOverlayPermission() =>
      _channel.invokeMethod('requestOverlayPermission');
  static Future<void> requestDeviceAdmin() =>
      _channel.invokeMethod('requestDeviceAdmin');
  static Future<void> requestDndAccess() =>
      _channel.invokeMethod('requestDndAccess');
}
