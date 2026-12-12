import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/daily_resets_screen.dart';
import 'screens/screen_rest_screen.dart';
import 'screens/settings_screen.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
  runApp(const IzTimeApp());
}

class IzTimeApp extends StatelessWidget {
  const IzTimeApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'izTIME!',
      debugShowCheckedModeBanner: false,
      theme: ThemeData.dark().copyWith(
        scaffoldBackgroundColor: const Color(0xFF0A0A0D),
        colorScheme: const ColorScheme.dark(
          primary: Color(0xFFDC2626),
          secondary: Color(0xFFFF3B30),
          surface: Color(0xFF141418),
        ),
      ),
      home: const _IzTimeShell(),
    );
  }
}

class _IzTimeShell extends StatefulWidget {
  const _IzTimeShell();

  @override
  State<_IzTimeShell> createState() => _IzTimeShellState();
}

class _IzTimeShellState extends State<_IzTimeShell> {
  int _tabIndex = 0;

  @override
  void initState() {
    super.initState();
    SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
  }

  @override
  Widget build(BuildContext context) {
    final pages = [
      const DailyResetsScreen(),
      ScreenRestScreen(onOpenSettings: () => setState(() => _tabIndex = 2)),
      const SettingsScreen(),
    ];

    return Scaffold(
      backgroundColor: const Color(0xFF0A0A0D),
      body: IndexedStack(
        index: _tabIndex,
        children: pages,
      ),
      bottomNavigationBar: Container(
        decoration: const BoxDecoration(
          color: Color(0xFF111115),
          border: Border(top: BorderSide(color: Color(0xFF222228))),
        ),
        child: NavigationBar(
          height: 64,
          backgroundColor: const Color(0xFF111115),
          indicatorColor: const Color(0x33DC2626),
          selectedIndex: _tabIndex,
          onDestinationSelected: (i) => setState(() => _tabIndex = i),
          destinations: const [
            NavigationDestination(
              icon: Icon(Icons.hourglass_bottom_outlined, color: Color(0xFF71717A)),
              selectedIcon: Icon(Icons.hourglass_bottom_rounded, color: Color(0xFFFF3B30)),
              label: 'Resets',
            ),
            NavigationDestination(
              icon: Icon(Icons.bedtime_outlined, color: Color(0xFF71717A)),
              selectedIcon: Icon(Icons.bedtime_rounded, color: Color(0xFFFF3B30)),
              label: 'Screen Rest',
            ),
            NavigationDestination(
              icon: Icon(Icons.tune_outlined, color: Color(0xFF71717A)),
              selectedIcon: Icon(Icons.tune_rounded, color: Color(0xFFFF3B30)),
              label: 'Settings',
            ),
          ],
        ),
      ),
    );
  }
}
