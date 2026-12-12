import 'dart:async';
import 'dart:math' as math;
import 'package:flutter/material.dart';
import '../services/native_bridge.dart';

class ScreenRestScreen extends StatefulWidget {
  final VoidCallback onOpenSettings;
  const ScreenRestScreen({super.key, required this.onOpenSettings});

  @override
  State<ScreenRestScreen> createState() => _ScreenRestScreenState();
}

class _ScreenRestScreenState extends State<ScreenRestScreen> with WidgetsBindingObserver {
  RestTimerState _state = const RestTimerState();
  RestSettings _settings = const RestSettings();
  PermissionsStatus _perms = const PermissionsStatus();

  int _selectedHours = 1;
  int _selectedMinutes = 0;
  Timer? _uiTicker;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _syncAll();
    _uiTicker = Timer.periodic(const Duration(seconds: 1), (_) {
      if (_state.isRunning && !_state.isPaused) {
        _syncTimerState();
      }
    });
  }

  @override
  void dispose() {
    _uiTicker?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _syncAll();
    }
  }

  Future<void> _syncAll() async {
    final results = await Future.wait([
      NativeBridge.getRestTimerState(),
      NativeBridge.getSettings(),
      NativeBridge.getPermissionsStatus(),
    ]);
    if (!mounted) return;
    setState(() {
      _state = results[0] as RestTimerState;
      _settings = results[1] as RestSettings;
      _perms = results[2] as PermissionsStatus;
    });
  }

  Future<void> _syncTimerState() async {
    final st = await NativeBridge.getRestTimerState();
    if (!mounted) return;
    setState(() => _state = st);
  }

  Future<void> _startTimer() async {
    final totalMinutes = _selectedHours * 60 + _selectedMinutes;
    if (totalMinutes <= 0) return;
    await NativeBridge.startRestTimer(totalMinutes * 60 * 1000);
    await _syncTimerState();
  }

  Future<void> _openCustomDurationDialog() async {
    final hCtrl = TextEditingController(text: _selectedHours.toString());
    final mCtrl = TextEditingController(text: _selectedMinutes.toString());
    final saved = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        backgroundColor: const Color(0xFF16161B),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(18),
          side: const BorderSide(color: Color(0xFF2A2A32)),
        ),
        title: const Text('Custom Timer', style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold)),
        content: Row(
          children: [
            Expanded(
              child: TextField(
                controller: hCtrl,
                keyboardType: TextInputType.number,
                style: const TextStyle(color: Colors.white, fontSize: 18, fontWeight: FontWeight.bold),
                textAlign: TextAlign.center,
                decoration: InputDecoration(
                  labelText: 'Hours',
                  labelStyle: const TextStyle(color: Color(0xFF9CA3AF)),
                  filled: true,
                  fillColor: const Color(0xFF222229),
                  border: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide.none),
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: TextField(
                controller: mCtrl,
                keyboardType: TextInputType.number,
                style: const TextStyle(color: Colors.white, fontSize: 18, fontWeight: FontWeight.bold),
                textAlign: TextAlign.center,
                decoration: InputDecoration(
                  labelText: 'Minutes',
                  labelStyle: const TextStyle(color: Color(0xFF9CA3AF)),
                  filled: true,
                  fillColor: const Color(0xFF222229),
                  border: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide.none),
                ),
              ),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Cancel', style: TextStyle(color: Color(0xFFA1A1AA))),
          ),
          ElevatedButton(
            style: ElevatedButton.styleFrom(
              backgroundColor: const Color(0xFFDC2626),
              foregroundColor: Colors.white,
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
            ),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Set'),
          ),
        ],
      ),
    );
    if (saved == true && mounted) {
      final h = (int.tryParse(hCtrl.text.trim()) ?? _selectedHours).clamp(0, 12);
      final m = (int.tryParse(mCtrl.text.trim()) ?? _selectedMinutes).clamp(0, 59);
      setState(() {
        _selectedHours = h;
        _selectedMinutes = m;
      });
    }
  }

  Future<void> _confirmCancelTimer() async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        backgroundColor: const Color(0xFF16161B),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(18),
          side: const BorderSide(color: Color(0xFF2A2A32)),
        ),
        title: const Text('Turn Off Timer?', style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold)),
        content: const Text(
          'Cancel the active Screen Rest Timer? Your screen will not lock automatically.',
          style: TextStyle(color: Color(0xFFA1A1AA)),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Keep Running', style: TextStyle(color: Color(0xFFA1A1AA))),
          ),
          ElevatedButton(
            style: ElevatedButton.styleFrom(
              backgroundColor: const Color(0xFFDC2626),
              foregroundColor: Colors.white,
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
            ),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Turn Off'),
          ),
        ],
      ),
    );
    if (confirmed == true) {
      await NativeBridge.cancelRestTimer();
      await _syncTimerState();
    }
  }

  String _formatClock(int ms) {
    final totalSec = (ms / 1000).ceil().clamp(0, 86400 * 7);
    final hrs = totalSec ~/ 3600;
    final mins = (totalSec % 3600) ~/ 60;
    final secs = totalSec % 60;
    if (hrs > 0) {
      return '${hrs.toString().padLeft(2, '0')}:${mins.toString().padLeft(2, '0')}:${secs.toString().padLeft(2, '0')}';
    }
    return '${mins.toString().padLeft(2, '0')}:${secs.toString().padLeft(2, '0')}';
  }

  @override
  Widget build(BuildContext context) {
    final selectedMs = (_selectedHours * 60 + _selectedMinutes) * 60 * 1000;
    final progress = _state.isRunning && _state.totalDurationMs > 0
        ? (_state.remainingMs / _state.totalDurationMs).clamp(0.0, 1.0)
        : 1.0;

    return Scaffold(
      backgroundColor: const Color(0xFF0A0A0D),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 32),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              // Header
              Row(
                children: [
                  const Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Screen Rest Timer',
                          style: TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.w900),
                        ),
                        SizedBox(height: 2),
                        Text(
                          'Silent dimmed alert • Auto DND & Screen Lock',
                          style: TextStyle(color: Color(0xFF8E8E93), fontSize: 12),
                        ),
                      ],
                    ),
                  ),
                  TextButton.icon(
                    onPressed: () => NativeBridge.previewSleepAlert(),
                    icon: const Icon(Icons.visibility_outlined, size: 16, color: Color(0xFFEF4444)),
                    label: const Text('Preview', style: TextStyle(color: Color(0xFFEF4444), fontSize: 12)),
                  ),
                ],
              ),

              // Permission warning banner if Device Admin or Overlay not enabled
              if (!_perms.restTimerReady) ...[
                const SizedBox(height: 14),
                InkWell(
                  borderRadius: BorderRadius.circular(14),
                  onTap: widget.onOpenSettings,
                  child: Container(
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: const Color(0xFF2B1C10),
                      borderRadius: BorderRadius.circular(14),
                      border: Border.all(color: const Color(0xFFD97706)),
                    ),
                    child: Row(
                      children: [
                        const Icon(Icons.warning_amber_rounded, color: Color(0xFFF59E0B), size: 22),
                        const SizedBox(width: 10),
                        const Expanded(
                          child: Text(
                            'Enable Screen Lock & Overlay permissions in Settings so the sleep alert can pop up and lock your screen.',
                            style: TextStyle(color: Color(0xFFFDE68A), fontSize: 12),
                          ),
                        ),
                        const Icon(Icons.chevron_right, color: Color(0xFFF59E0B)),
                      ],
                    ),
                  ),
                ),
              ],

              const SizedBox(height: 26),

              // Circular Timer Ring
              Center(
                child: SizedBox(
                  width: 230,
                  height: 230,
                  child: CustomPaint(
                    painter: _RestRingPainter(
                      progress: progress,
                      isActive: _state.isRunning,
                      isPaused: _state.isPaused,
                    ),
                    child: Center(
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Text(
                            _state.isRunning
                                ? (_state.isPaused ? 'PAUSED' : 'RESTING IN')
                                : 'DURATION',
                            style: const TextStyle(
                              color: Color(0xFF9CA3AF),
                              fontSize: 11,
                              fontWeight: FontWeight.bold,
                              letterSpacing: 1.5,
                            ),
                          ),
                          const SizedBox(height: 6),
                          Text(
                            _formatClock(_state.isRunning ? _state.remainingMs : selectedMs),
                            style: const TextStyle(
                              color: Colors.white,
                              fontSize: 40,
                              fontWeight: FontWeight.w900,
                              fontFeatures: [FontFeature.tabularFigures()],
                            ),
                          ),
                          const SizedBox(height: 6),
                          Text(
                            '${_settings.alertCountdownSeconds}s silent alert • +${_settings.extendMinutes}m extend',
                            style: const TextStyle(color: Color(0xFF71717A), fontSize: 11),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),

              const SizedBox(height: 26),

              // Controls when timer is NOT running
              if (!_state.isRunning) ...[
                const Text(
                  'Quick Presets',
                  style: TextStyle(color: Color(0xFFA1A1AA), fontSize: 13, fontWeight: FontWeight.w600),
                ),
                const SizedBox(height: 10),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    _presetChip('15m', 0, 15),
                    _presetChip('30m', 0, 30),
                    _presetChip('45m', 0, 45),
                    _presetChip('1h', 1, 0),
                    _presetChip('1h 30m', 1, 30),
                    _presetChip('2h', 2, 0),
                  ],
                ),
                const SizedBox(height: 18),
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                  decoration: BoxDecoration(
                    color: const Color(0xFF141418),
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: const Color(0xFF27272F)),
                  ),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceEvenly,
                    children: [
                      _stepper(
                        label: 'Hours',
                        value: _selectedHours,
                        onDec: () => setState(() => _selectedHours = (_selectedHours - 1).clamp(0, 12)),
                        onInc: () => setState(() => _selectedHours = (_selectedHours + 1).clamp(0, 12)),
                      ),
                      Container(width: 1, height: 42, color: const Color(0xFF27272F)),
                      _stepper(
                        label: 'Minutes',
                        value: _selectedMinutes,
                        onDec: () => setState(() => _selectedMinutes = (_selectedMinutes - 1 + 60) % 60),
                        onInc: () => setState(() => _selectedMinutes = (_selectedMinutes + 1) % 60),
                        onTapValue: _openCustomDurationDialog,
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 22),
                SizedBox(
                  width: double.infinity,
                  height: 54,
                  child: ElevatedButton.icon(
                    style: ElevatedButton.styleFrom(
                      backgroundColor: const Color(0xFFDC2626),
                      foregroundColor: Colors.white,
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
                    ),
                    onPressed: selectedMs > 0 ? _startTimer : null,
                    icon: const Icon(Icons.bedtime_rounded),
                    label: const Text(
                      'Start Screen Rest Timer',
                      style: TextStyle(fontSize: 16, fontWeight: FontWeight.bold),
                    ),
                  ),
                ),
              ] else ...[
                // Active Timer Controls
                Row(
                  children: [
                    Expanded(
                      child: SizedBox(
                        height: 52,
                        child: ElevatedButton.icon(
                          style: ElevatedButton.styleFrom(
                            backgroundColor: const Color(0xFF27272F),
                            foregroundColor: Colors.white,
                            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                          ),
                          onPressed: () async {
                            if (_state.isPaused) {
                              await NativeBridge.resumeRestTimer();
                            } else {
                              await NativeBridge.pauseRestTimer();
                            }
                            await _syncTimerState();
                          },
                          icon: Icon(_state.isPaused ? Icons.play_arrow_rounded : Icons.pause_rounded),
                          label: Text(_state.isPaused ? 'Resume' : 'Pause',
                              style: const TextStyle(fontWeight: FontWeight.bold)),
                        ),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: SizedBox(
                        height: 52,
                        child: ElevatedButton.icon(
                          style: ElevatedButton.styleFrom(
                            backgroundColor: const Color(0xFF451A1A),
                            foregroundColor: const Color(0xFFFF453A),
                            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                          ),
                          onPressed: _confirmCancelTimer,
                          icon: const Icon(Icons.close_rounded),
                          label: const Text('Cancel', style: TextStyle(fontWeight: FontWeight.bold)),
                        ),
                      ),
                    ),
                  ],
                ),
              ],

              const SizedBox(height: 22),

              // Behavior Info Card
              Container(
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: const Color(0xFF141418),
                  borderRadius: BorderRadius.circular(16),
                  border: Border.all(color: const Color(0xFF222229)),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text(
                      'When Timer Ends:',
                      style: TextStyle(color: Colors.white, fontSize: 13, fontWeight: FontWeight.bold),
                    ),
                    const SizedBox(height: 8),
                    _infoRow(Icons.brightness_2_outlined,
                        'Screen dims & silent ${_settings.alertCountdownSeconds}s alert appears (no sound/vibrate)'),
                    const SizedBox(height: 6),
                    _infoRow(Icons.add_alarm_outlined,
                        'Tap "Extend" to add +${_settings.extendMinutes} min and keep using your phone'),
                    const SizedBox(height: 6),
                    _infoRow(Icons.lock_outline,
                        'If ignored: ${_settings.pauseMediaOnSleep ? 'Pauses media, ' : ''}${_settings.enableDndOnSleep ? 'turns on Do Not Disturb, ' : ''}and locks screen'),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _presetChip(String label, int hrs, int mins) {
    final selected = _selectedHours == hrs && _selectedMinutes == mins;
    return ChoiceChip(
      label: Text(label),
      selected: selected,
      selectedColor: const Color(0xFFDC2626),
      backgroundColor: const Color(0xFF18181D),
      side: BorderSide(color: selected ? const Color(0xFFEF4444) : const Color(0xFF2C2C34)),
      labelStyle: TextStyle(
        color: selected ? Colors.white : const Color(0xFFD4D4D8),
        fontWeight: FontWeight.bold,
      ),
      onSelected: (_) => setState(() {
        _selectedHours = hrs;
        _selectedMinutes = mins;
      }),
    );
  }

  Widget _stepper({
    required String label,
    required int value,
    required VoidCallback onDec,
    required VoidCallback onInc,
    VoidCallback? onTapValue,
  }) {
    return Column(
      children: [
        Text(label, style: const TextStyle(color: Color(0xFF8E8E93), fontSize: 12)),
        const SizedBox(height: 4),
        Row(
          children: [
            IconButton(
              onPressed: onDec,
              icon: const Icon(Icons.remove_circle_outline, color: Color(0xFFA1A1AA)),
              visualDensity: VisualDensity.compact,
            ),
            InkWell(
              borderRadius: BorderRadius.circular(8),
              onTap: onTapValue ?? _openCustomDurationDialog,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                child: SizedBox(
                  width: 34,
                  child: Text(
                    value.toString().padLeft(2, '0'),
                    textAlign: TextAlign.center,
                    style: const TextStyle(color: Colors.white, fontSize: 20, fontWeight: FontWeight.bold),
                  ),
                ),
              ),
            ),
            IconButton(
              onPressed: onInc,
              icon: const Icon(Icons.add_circle_outline, color: Color(0xFFEF4444)),
              visualDensity: VisualDensity.compact,
            ),
          ],
        ),
      ],
    );
  }

  Widget _infoRow(IconData icon, String text) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(icon, size: 16, color: const Color(0xFFEF4444)),
        const SizedBox(width: 8),
        Expanded(
          child: Text(text, style: const TextStyle(color: Color(0xFFA1A1AA), fontSize: 12)),
        ),
      ],
    );
  }
}

class _RestRingPainter extends CustomPainter {
  final double progress;
  final bool isActive;
  final bool isPaused;

  _RestRingPainter({
    required this.progress,
    required this.isActive,
    required this.isPaused,
  });

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = (math.min(size.width, size.height) / 2) - 10;

    final trackPaint = Paint()
      ..color = const Color(0xFF1F1F26)
      ..style = PaintingStyle.stroke
      ..strokeWidth = 10;
    canvas.drawCircle(center, radius, trackPaint);

    final activeColor = !isActive
        ? const Color(0xFF3F3F46)
        : isPaused
            ? const Color(0xFFF59E0B)
            : const Color(0xFFEF4444);

    final arcPaint = Paint()
      ..color = activeColor
      ..style = PaintingStyle.stroke
      ..strokeCap = StrokeCap.round
      ..strokeWidth = 10;

    final sweep = 2 * math.pi * progress;
    canvas.drawArc(
      Rect.fromCircle(center: center, radius: radius),
      -math.pi / 2,
      sweep,
      false,
      arcPaint,
    );
  }

  @override
  bool shouldRepaint(covariant _RestRingPainter oldDelegate) =>
      oldDelegate.progress != progress ||
      oldDelegate.isActive != isActive ||
      oldDelegate.isPaused != isPaused;
}
