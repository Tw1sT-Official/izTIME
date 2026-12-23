import 'package:audioplayers/audioplayers.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/alarm_clock_screen.dart';
import 'screens/daily_resets_screen.dart';
import 'screens/screen_rest_screen.dart';
import 'screens/settings_screen.dart';
import 'services/native_bridge.dart';
import 'widgets/iztime_sidebar.dart';
import 'widgets/twist_splash_screen.dart';

final AudioPlayer _introPlayer = AudioPlayer();

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
  runApp(const IzTimeApp());
}

class IzTimeApp extends StatelessWidget {
  final bool showSplash;
  const IzTimeApp({super.key, this.showSplash = true});

  @override
  Widget build(BuildContext context) {
    const shell = _IzTimeShell();
    return MaterialApp(
      title: 'izTIME!',
      debugShowCheckedModeBanner: false,
      theme: ThemeData.dark().copyWith(
        scaffoldBackgroundColor: const Color(0xFF0A0A0D),
        colorScheme: const ColorScheme.dark(
          primary: Color(0xFFFF1A2E),
          secondary: Color(0xFFE51930),
          surface: Color(0xFF141418),
        ),
      ),
      home: showSplash
          ? Tw1sTSplashScreen(
              logoAssetPath: 'assets/twist-logo-web.png',
              nextScreen: shell,
              onStartAudio: () {
                _introPlayer.play(AssetSource('twist_intro_audio.wav'));
              },
              onStopAudio: () {
                _introPlayer.stop();
              },
            )
          : shell,
    );
  }
}

class _IzTimeShell extends StatefulWidget {
  const _IzTimeShell();

  @override
  State<_IzTimeShell> createState() => _IzTimeShellState();
}

class _IzTimeShellState extends State<_IzTimeShell> {
  final GlobalKey<ScaffoldState> _scaffoldKey = GlobalKey<ScaffoldState>();
  int _sectionIndex = 0; // 0: Resets, 1: Alarms, 2: Screen Rest, 3: Settings

  static const _titles = [
    'DAILY RESETS',
    'ALARM CLOCK',
    'SCREEN REST',
    'SETTINGS',
  ];

  @override
  void initState() {
    super.initState();
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
  }

  void _showAboutDialog() {
    showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        backgroundColor: const Color(0xFF101018),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(18),
          side: const BorderSide(color: Color(0xFF262634)),
        ),
        title: Row(
          children: [
            Image.asset('assets/icon/iztime_icon.png', width: 32, height: 32),
            const SizedBox(width: 10),
            const Text('izTIME! v0.3.1', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w900)),
          ],
        ),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Image.asset('assets/twist_logo.png', height: 64),
            const SizedBox(height: 12),
            const Text(
              'Daily Resets Tracker, Loud DND-Bypass Wake-Up Alarm Clock, and Screen Rest Timer by Tw1sT.',
              textAlign: TextAlign.center,
              style: TextStyle(fontSize: 12.5, color: Colors.white70, height: 1.4),
            ),
          ],
        ),
        actions: [
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: const Color(0xFFFF1A2E)),
            onPressed: () => Navigator.pop(ctx),
            child: const Text('Close'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final pages = [
      const DailyResetsScreen(),
      AlarmClockScreen(onOpenSettings: () => setState(() => _sectionIndex = 3)),
      ScreenRestScreen(onOpenSettings: () => setState(() => _sectionIndex = 3)),
      const SettingsScreen(),
    ];

    return GestureDetector(
      // Tw1sT Standard: Right-to-Left swipe back returns from Screen Rest / Settings to Resets
      onHorizontalDragEnd: (details) {
        if ((details.primaryVelocity ?? 0) < -400 && _sectionIndex >= 2) {
          setState(() => _sectionIndex = 0);
        }
      },
      child: Scaffold(
        key: _scaffoldKey,
        backgroundColor: const Color(0xFF0A0A0D),
        drawerEdgeDragWidth: 42,
        drawer: IzTimeSidebar(
          activeIndex: _sectionIndex,
          onSelectSection: (idx) => setState(() => _sectionIndex = idx),
          onAbout: _showAboutDialog,
          onShareApp: () async {
            final messenger = ScaffoldMessenger.of(context);
            final ok = await NativeBridge.shareAppApk();
            if (!ok) {
              messenger.showSnackBar(const SnackBar(content: Text('Could not share izTIME! APK')));
            }
          },
        ),
        appBar: AppBar(
          backgroundColor: const Color(0xFF101018),
          elevation: 0,
          leading: IconButton(
            icon: const Icon(Icons.menu_rounded, color: Colors.white),
            tooltip: 'Open Sidebar',
            onPressed: () => _scaffoldKey.currentState?.openDrawer(),
          ),
          title: Row(
            children: [
              Image.asset('assets/icon/iztime_icon.png', width: 24, height: 24),
              const SizedBox(width: 9),
              Text(
                _titles[_sectionIndex],
                style: const TextStyle(
                  color: Color(0xFFFF1A2E),
                  fontWeight: FontWeight.w900,
                  fontSize: 15,
                  letterSpacing: 1.6,
                ),
              ),
            ],
          ),
        ),
        body: IndexedStack(
          index: _sectionIndex,
          children: pages,
        ),
        bottomNavigationBar: _sectionIndex < 2
            ? Container(
                decoration: const BoxDecoration(
                  color: Color(0xFF111115),
                  border: Border(top: BorderSide(color: Color(0xFF222228))),
                ),
                child: NavigationBar(
                  height: 60,
                  backgroundColor: const Color(0xFF111115),
                  indicatorColor: const Color(0x33FF1A2E),
                  selectedIndex: _sectionIndex,
                  onDestinationSelected: (i) => setState(() => _sectionIndex = i),
                  destinations: const [
                    NavigationDestination(
                      icon: Icon(Icons.hourglass_bottom_outlined, color: Color(0xFF71717A)),
                      selectedIcon: Icon(Icons.hourglass_bottom_rounded, color: Color(0xFFFF1A2E)),
                      label: 'Resets',
                    ),
                    NavigationDestination(
                      icon: Icon(Icons.alarm_outlined, color: Color(0xFF71717A)),
                      selectedIcon: Icon(Icons.alarm_rounded, color: Color(0xFFFF1A2E)),
                      label: 'Alarms',
                    ),
                  ],
                ),
              )
            : null,
      ),
    );
  }
}
