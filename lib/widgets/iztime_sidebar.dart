import 'package:flutter/material.dart';

class IzTimeSidebar extends StatefulWidget {
  final int activeIndex; // 0: Resets, 1: Alarms, 2: Screen Rest, 3: Settings
  final ValueChanged<int> onSelectSection;
  final VoidCallback onAbout;
  final VoidCallback onShareApp;

  const IzTimeSidebar({
    super.key,
    required this.activeIndex,
    required this.onSelectSection,
    required this.onAbout,
    required this.onShareApp,
  });

  @override
  State<IzTimeSidebar> createState() => _IzTimeSidebarState();
}

class _IzTimeSidebarState extends State<IzTimeSidebar> {
  static const Color _kRed = Color(0xFFFF1A2E);

  // All accordions MUST start collapsed every single time the Sidebar opens (Tw1sT Standard)
  bool _openMain = false;
  bool _openTools = false;
  bool _openSystem = false;

  void _runAndClose(VoidCallback fn) {
    Navigator.of(context).pop();
    fn();
  }

  @override
  Widget build(BuildContext context) {
    return Drawer(
      width: 288,
      backgroundColor: const Color(0xFF0A0A10),
      shape: const RoundedRectangleBorder(borderRadius: BorderRadius.zero),
      child: SafeArea(
        child: Column(
          children: [
            // 1. Tw1sT Sidebar Header
            Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: const Color(0xFF101018),
                border: Border(
                  bottom: BorderSide(color: _kRed.withValues(alpha: 0.35)),
                ),
              ),
              child: Row(
                children: [
                  Image.asset('assets/icon/iztime_icon.png', width: 34, height: 34),
                  const SizedBox(width: 10),
                  const Expanded(
                    child: Text(
                      'IZTIME!',
                      style: TextStyle(
                        color: _kRed,
                        fontWeight: FontWeight.w900,
                        fontSize: 16,
                        letterSpacing: 1.8,
                      ),
                    ),
                  ),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                    decoration: BoxDecoration(
                      color: _kRed.withValues(alpha: 0.14),
                      borderRadius: BorderRadius.circular(999),
                      border: Border.all(color: _kRed.withValues(alpha: 0.5)),
                    ),
                    child: const Text(
                      'v0.3.1',
                      style: TextStyle(
                        color: _kRed,
                        fontSize: 11,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                ],
              ),
            ),

            // 2. Collapsible Accordions (all start collapsed)
            Expanded(
              child: ListView(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 8),
                children: [
                  _accordionHeader(
                    title: 'TIMERS & ALARMS',
                    expanded: _openMain,
                    onTap: () => setState(() => _openMain = !_openMain),
                  ),
                  if (_openMain) ...[
                    _menuItem(
                      icon: Icons.hourglass_bottom_rounded,
                      label: 'Daily Resets',
                      selected: widget.activeIndex == 0,
                      onTap: () => _runAndClose(() => widget.onSelectSection(0)),
                    ),
                    _menuItem(
                      icon: Icons.alarm_rounded,
                      label: 'Alarm Clock',
                      selected: widget.activeIndex == 1,
                      onTap: () => _runAndClose(() => widget.onSelectSection(1)),
                    ),
                  ],

                  _accordionHeader(
                    title: 'SLEEP & FOCUS',
                    expanded: _openTools,
                    onTap: () => setState(() => _openTools = !_openTools),
                  ),
                  if (_openTools) ...[
                    _menuItem(
                      icon: Icons.bedtime_rounded,
                      label: 'Screen Rest Timer',
                      selected: widget.activeIndex == 2,
                      onTap: () => _runAndClose(() => widget.onSelectSection(2)),
                    ),
                  ],

                  _accordionHeader(
                    title: 'SYSTEM',
                    expanded: _openSystem,
                    onTap: () => setState(() => _openSystem = !_openSystem),
                  ),
                  if (_openSystem) ...[
                    _menuItem(
                      icon: Icons.tune_rounded,
                      label: 'Settings & Permissions',
                      selected: widget.activeIndex == 3,
                      onTap: () => _runAndClose(() => widget.onSelectSection(3)),
                    ),
                    _menuItem(
                      icon: Icons.info_outline_rounded,
                      label: 'About izTIME!',
                      onTap: () => _runAndClose(widget.onAbout),
                    ),
                  ],
                ],
              ),
            ),

            // 3. Pinned Share App Button at Bottom (Exact Tw1sT Blueprint)
            Container(
              decoration: BoxDecoration(
                color: const Color(0xFF101018),
                border: Border(
                  top: BorderSide(color: _kRed.withValues(alpha: 0.35)),
                ),
              ),
              child: ListTile(
                dense: true,
                leading: const Icon(Icons.share_rounded, color: _kRed, size: 22),
                title: const Text(
                  'Share izTIME!',
                  style: TextStyle(fontWeight: FontWeight.w800, fontSize: 13.5),
                ),
                subtitle: const Text(
                  'Send izTIME! APK via Android Share',
                  style: TextStyle(fontSize: 11, color: Colors.white60),
                ),
                onTap: () => _runAndClose(widget.onShareApp),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _accordionHeader({
    required String title,
    required bool expanded,
    required VoidCallback onTap,
  }) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(8),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 10),
        child: Row(
          children: [
            Icon(
              expanded ? Icons.keyboard_arrow_down : Icons.keyboard_arrow_right,
              size: 16,
              color: _kRed,
            ),
            const SizedBox(width: 6),
            Text(
              title,
              style: const TextStyle(
                fontSize: 11,
                fontWeight: FontWeight.w800,
                letterSpacing: 1.2,
                color: Colors.white60,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _menuItem({
    required IconData icon,
    required String label,
    bool selected = false,
    required VoidCallback onTap,
  }) {
    return ListTile(
      dense: true,
      visualDensity: const VisualDensity(vertical: -2),
      selected: selected,
      selectedTileColor: _kRed.withValues(alpha: 0.14),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
      leading: Icon(icon, size: 19, color: selected ? _kRed : Colors.white60),
      title: Text(
        label,
        style: TextStyle(
          fontSize: 13,
          color: selected ? Colors.white : Colors.white70,
          fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
        ),
      ),
      onTap: onTap,
    );
  }
}
