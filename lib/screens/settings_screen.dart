import 'package:flutter/material.dart';
import '../services/native_bridge.dart';

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key});

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> with WidgetsBindingObserver {
  RestSettings _settings = const RestSettings();
  PermissionsStatus _perms = const PermissionsStatus();

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _load();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _load();
    }
  }

  Future<void> _load() async {
    final s = await NativeBridge.getSettings();
    final p = await NativeBridge.getPermissionsStatus();
    if (!mounted) return;
    setState(() {
      _settings = s;
      _perms = p;
    });
  }

  Future<void> _updateSettings(RestSettings updated) async {
    final saved = await NativeBridge.saveSettings(updated);
    if (!mounted) return;
    setState(() => _settings = saved);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0A0A0D),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 32),
          children: [
            const Text(
              'Settings & Permissions',
              style: TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.w900),
            ),
            const SizedBox(height: 4),
            const Text(
              'Customize Screen Rest Timer and grant system access.',
              style: TextStyle(color: Color(0xFF8E8E93), fontSize: 12),
            ),

            const SizedBox(height: 22),
            _sectionTitle('SCREEN REST TIMER'),
            const SizedBox(height: 10),

            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: const Color(0xFF141418),
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: const Color(0xFF27272F)),
              ),
              child: Material(
                color: Colors.transparent,
                child: Column(
                  children: [
                  // Alert Countdown Slider
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      const Text('Silent Alert Countdown',
                          style: TextStyle(color: Colors.white, fontSize: 14, fontWeight: FontWeight.w600)),
                      Text('${_settings.alertCountdownSeconds}s',
                          style: const TextStyle(color: Color(0xFFEF4444), fontWeight: FontWeight.bold)),
                    ],
                  ),
                  Slider(
                    value: _settings.alertCountdownSeconds.toDouble().clamp(10, 120),
                    min: 10,
                    max: 120,
                    divisions: 22,
                    activeColor: const Color(0xFFDC2626),
                    inactiveColor: const Color(0xFF27272F),
                    onChanged: (v) => _updateSettings(
                      _settings.copyWith(alertCountdownSeconds: v.round()),
                    ),
                  ),
                  const Divider(color: Color(0xFF222229)),

                  // Extend Duration Slider
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      const Text('Extend Button Duration',
                          style: TextStyle(color: Colors.white, fontSize: 14, fontWeight: FontWeight.w600)),
                      Text('+${_settings.extendMinutes} min',
                          style: const TextStyle(color: Color(0xFFEF4444), fontWeight: FontWeight.bold)),
                    ],
                  ),
                  Slider(
                    value: _settings.extendMinutes.toDouble().clamp(5, 60),
                    min: 5,
                    max: 60,
                    divisions: 11,
                    activeColor: const Color(0xFFDC2626),
                    inactiveColor: const Color(0xFF27272F),
                    onChanged: (v) => _updateSettings(
                      _settings.copyWith(extendMinutes: v.round()),
                    ),
                  ),
                  const Divider(color: Color(0xFF222229)),

                  // Toggles
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    activeThumbColor: const Color(0xFFEF4444),
                    title: const Text('Enable Do Not Disturb on Sleep',
                        style: TextStyle(color: Colors.white, fontSize: 14)),
                    subtitle: const Text('Silences calls & alerts when screen locks',
                        style: TextStyle(color: Color(0xFF71717A), fontSize: 12)),
                    value: _settings.enableDndOnSleep,
                    onChanged: (v) => _updateSettings(_settings.copyWith(enableDndOnSleep: v)),
                  ),
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    activeThumbColor: const Color(0xFFEF4444),
                    title: const Text('Pause Media on Sleep',
                        style: TextStyle(color: Colors.white, fontSize: 14)),
                    subtitle: const Text('Stops YouTube, TikTok & music automatically',
                        style: TextStyle(color: Color(0xFF71717A), fontSize: 12)),
                    value: _settings.pauseMediaOnSleep,
                    onChanged: (v) => _updateSettings(_settings.copyWith(pauseMediaOnSleep: v)),
                  ),
                  ],
                ),
              ),
            ),

            const SizedBox(height: 24),
            _sectionTitle('SYSTEM PERMISSIONS'),
            const SizedBox(height: 10),

            _permCard(
              title: 'Device Admin (Screen Lock)',
              subtitle: 'Required to lock & turn off the screen automatically',
              granted: _perms.deviceAdmin,
              onTap: () async {
                await NativeBridge.requestDeviceAdmin();
                await Future.delayed(const Duration(milliseconds: 500));
                _load();
              },
            ),
            const SizedBox(height: 8),
            _permCard(
              title: 'Display Over Other Apps',
              subtitle: 'Allows the silent dimmed sleep alert to pop up over videos/games',
              granted: _perms.overlay,
              onTap: () async {
                await NativeBridge.requestOverlayPermission();
              },
            ),
            const SizedBox(height: 8),
            _permCard(
              title: 'Do Not Disturb Override',
              subtitle: 'Silences alerts on Screen Rest AND lets Wake-Up Alarms ring loud through DND',
              granted: _perms.dndAccess,
              onTap: () async {
                await NativeBridge.requestDndAccess();
              },
            ),
            const SizedBox(height: 8),
            _permCard(
              title: 'Notifications',
              subtitle: 'For daily reset reminders and ongoing rest timer status',
              granted: _perms.notifications,
              onTap: () async {
                await NativeBridge.requestNotificationPermission();
                await Future.delayed(const Duration(milliseconds: 500));
                _load();
              },
            ),
            const SizedBox(height: 8),
            _permCard(
              title: 'Exact Alarms',
              subtitle: 'Ensures daily resets fire on the exact minute even in Doze mode',
              granted: _perms.exactAlarms,
              onTap: () async {
                await NativeBridge.requestExactAlarmPermission();
              },
            ),

            const SizedBox(height: 14),
            OutlinedButton.icon(
              onPressed: NativeBridge.openAppSettings,
              icon: const Icon(Icons.settings_applications_outlined, size: 18),
              label: const Text('Open Android System App Settings'),
              style: OutlinedButton.styleFrom(
                foregroundColor: Colors.white70,
                side: const BorderSide(color: Color(0xFF27272F)),
                padding: const EdgeInsets.symmetric(vertical: 12),
              ),
            ),

            const SizedBox(height: 24),
            const Center(
              child: Text(
                'izTIME! v0.3.1 • by TW1ST',
                style: TextStyle(color: Color(0xFF52525B), fontSize: 12),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _sectionTitle(String text) {
    return Text(
      text,
      style: const TextStyle(
        color: Color(0xFFEF4444),
        fontSize: 11,
        fontWeight: FontWeight.bold,
        letterSpacing: 1.4,
      ),
    );
  }

  Widget _permCard({
    required String title,
    required String subtitle,
    required bool granted,
    required VoidCallback onTap,
  }) {
    return InkWell(
      borderRadius: BorderRadius.circular(14),
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
        decoration: BoxDecoration(
          color: const Color(0xFF141418),
          borderRadius: BorderRadius.circular(14),
          border: Border.all(
            color: granted ? const Color(0xFF1E3A2A) : const Color(0xFF3F2A18),
          ),
        ),
        child: Row(
          children: [
            Icon(
              granted ? Icons.check_circle_rounded : Icons.error_outline_rounded,
              color: granted ? const Color(0xFF34C759) : const Color(0xFFF59E0B),
              size: 22,
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(title, style: const TextStyle(color: Colors.white, fontSize: 14, fontWeight: FontWeight.w600)),
                  const SizedBox(height: 2),
                  Text(subtitle, style: const TextStyle(color: Color(0xFF8E8E93), fontSize: 11)),
                ],
              ),
            ),
            const SizedBox(width: 8),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              decoration: BoxDecoration(
                color: granted ? const Color(0xFF132A1C) : const Color(0xFF451A1A),
                borderRadius: BorderRadius.circular(8),
              ),
              child: Text(
                granted ? 'Active' : 'Enable',
                style: TextStyle(
                  color: granted ? const Color(0xFF34C759) : const Color(0xFFFF453A),
                  fontSize: 11,
                  fontWeight: FontWeight.bold,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
