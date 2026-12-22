import 'package:flutter/material.dart';
import '../services/native_bridge.dart';

class AlarmClockScreen extends StatefulWidget {
  final VoidCallback? onOpenSettings;
  const AlarmClockScreen({super.key, this.onOpenSettings});

  @override
  State<AlarmClockScreen> createState() => _AlarmClockScreenState();
}

class _AlarmClockScreenState extends State<AlarmClockScreen> with WidgetsBindingObserver {
  static const Color _kRed = Color(0xFFFF1A2E);
  static const Color _kCard = Color(0xFF14141B);
  static const Color _kBorder = Color(0xFF262634);

  List<WakeAlarmItem> _alarms = [];
  PermissionsStatus _perms = const PermissionsStatus();
  bool _loading = true;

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
    if (state == AppLifecycleState.resumed) _load();
  }

  Future<void> _load() async {
    final alarms = await NativeBridge.getAlarms();
    final perms = await NativeBridge.getPermissionsStatus();
    if (!mounted) return;
    setState(() {
      _alarms = alarms;
      _perms = perms;
      _loading = false;
    });
  }

  Future<void> _openEditor([WakeAlarmItem? existing]) async {
    TimeOfDay selectedTime = existing != null
        ? TimeOfDay(hour: existing.hour, minute: existing.minute)
        : const TimeOfDay(hour: 7, minute: 0);
    final labelCtrl = TextEditingController(text: existing?.label ?? 'Wake Up');
    final days = Set<int>.from(existing?.repeatDays ?? const []);
    String ringtoneUri = existing?.ringtoneUri ?? '';
    String ringtoneTitle = existing?.ringtoneTitle ?? 'Default Alarm';
    bool vibrate = existing?.vibrate ?? true;
    int snoozeMin = existing?.snoozeMinutes ?? 5;

    const dayLabels = [
      (1, 'M'), (2, 'T'), (3, 'W'), (4, 'T'), (5, 'F'), (6, 'S'), (7, 'S'),
    ];

    final saved = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      backgroundColor: const Color(0xFF101018),
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(22)),
      ),
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setM) {
          final isPm = selectedTime.hour >= 12;
          final h12 = selectedTime.hour % 12 == 0 ? 12 : selectedTime.hour % 12;
          final timeStr =
              '${h12.toString().padLeft(2, '0')}:${selectedTime.minute.toString().padLeft(2, '0')} ${isPm ? 'PM' : 'AM'}';

          return Padding(
            padding: EdgeInsets.only(bottom: MediaQuery.of(ctx).viewInsets.bottom),
            child: SafeArea(
              child: SingleChildScrollView(
                padding: const EdgeInsets.fromLTRB(18, 16, 18, 22),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Row(
                      children: [
                        const Icon(Icons.alarm_rounded, color: _kRed, size: 20),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            existing == null ? 'NEW WAKE-UP ALARM' : 'EDIT ALARM',
                            style: const TextStyle(
                              color: _kRed,
                              fontWeight: FontWeight.w900,
                              fontSize: 12.5,
                              letterSpacing: 1.4,
                            ),
                          ),
                        ),
                        IconButton(
                          icon: const Icon(Icons.close, color: Colors.white54, size: 20),
                          onPressed: () => Navigator.pop(ctx, false),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),

                    // Big Tappable Time Display
                    InkWell(
                      onTap: () async {
                        final picked = await showTimePicker(
                          context: ctx,
                          initialTime: selectedTime,
                        );
                        if (picked != null) setM(() => selectedTime = picked);
                      },
                      borderRadius: BorderRadius.circular(16),
                      child: Container(
                        padding: const EdgeInsets.symmetric(vertical: 18),
                        decoration: BoxDecoration(
                          color: _kCard,
                          borderRadius: BorderRadius.circular(16),
                          border: Border.all(color: _kRed.withValues(alpha: 0.45)),
                        ),
                        child: Column(
                          children: [
                            Text(
                              timeStr,
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 38,
                                fontWeight: FontWeight.w900,
                                letterSpacing: 1.2,
                              ),
                            ),
                            const SizedBox(height: 4),
                            const Text(
                              'Tap to change time',
                              style: TextStyle(color: Colors.white54, fontSize: 11),
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 14),

                    TextField(
                      controller: labelCtrl,
                      style: const TextStyle(color: Colors.white, fontSize: 14),
                      decoration: InputDecoration(
                        labelText: 'Alarm Label',
                        labelStyle: const TextStyle(color: Colors.white54, fontSize: 12),
                        filled: true,
                        fillColor: _kCard,
                        isDense: true,
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(12),
                          borderSide: const BorderSide(color: _kBorder),
                        ),
                      ),
                    ),
                    const SizedBox(height: 14),

                    const Text(
                      'REPEAT DAYS',
                      style: TextStyle(
                        color: Colors.white54,
                        fontSize: 10.5,
                        fontWeight: FontWeight.w800,
                        letterSpacing: 1.2,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: dayLabels.map((entry) {
                        final sel = days.contains(entry.$1);
                        return GestureDetector(
                          onTap: () => setM(() {
                            if (sel) {
                              days.remove(entry.$1);
                            } else {
                              days.add(entry.$1);
                            }
                          }),
                          child: Container(
                            width: 38,
                            height: 38,
                            alignment: Alignment.center,
                            decoration: BoxDecoration(
                              shape: BoxShape.circle,
                              color: sel ? _kRed : _kCard,
                              border: Border.all(color: sel ? _kRed : _kBorder),
                            ),
                            child: Text(
                              entry.$2,
                              style: TextStyle(
                                color: sel ? Colors.white : Colors.white60,
                                fontWeight: FontWeight.w800,
                                fontSize: 12.5,
                              ),
                            ),
                          ),
                        );
                      }).toList(),
                    ),
                    const SizedBox(height: 14),

                    // Custom Ringtone Picker
                    ListTile(
                      contentPadding: const EdgeInsets.symmetric(horizontal: 12, vertical: 2),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                        side: const BorderSide(color: _kBorder),
                      ),
                      tileColor: _kCard,
                      leading: const Icon(Icons.music_note_rounded, color: _kRed),
                      title: const Text('Alarm Ringtone', style: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700)),
                      subtitle: Text(ringtoneTitle, style: const TextStyle(color: Colors.white60, fontSize: 12)),
                      trailing: const Icon(Icons.chevron_right, color: Colors.white54),
                      onTap: () async {
                        final picked = await NativeBridge.pickRingtone(ringtoneUri);
                        if (picked != null && ctx.mounted) {
                          setM(() {
                            ringtoneUri = picked['uri'] ?? '';
                            ringtoneTitle = picked['title'] ?? 'Custom Ringtone';
                          });
                        }
                      },
                    ),
                    const SizedBox(height: 10),

                    // Vibration & Snooze
                    SwitchListTile(
                      contentPadding: const EdgeInsets.symmetric(horizontal: 6),
                      activeThumbColor: _kRed,
                      title: const Text('Strong Vibration', style: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w600)),
                      subtitle: const Text('Forces max alarm volume & bypasses DND', style: TextStyle(fontSize: 11.5, color: Colors.white54)),
                      value: vibrate,
                      onChanged: (v) => setM(() => vibrate = v),
                    ),

                    Row(
                      children: [
                        const Text('Snooze:', style: TextStyle(color: Colors.white70, fontSize: 13)),
                        const SizedBox(width: 10),
                        for (final m in [5, 10, 15])
                          Padding(
                            padding: const EdgeInsets.only(right: 8),
                            child: ChoiceChip(
                              label: Text('${m}m', style: const TextStyle(fontSize: 11.5)),
                              selected: snoozeMin == m,
                              selectedColor: _kRed.withValues(alpha: 0.22),
                              onSelected: (_) => setM(() => snoozeMin = m),
                            ),
                          ),
                      ],
                    ),
                    const SizedBox(height: 16),

                    SizedBox(
                      height: 48,
                      child: FilledButton.icon(
                        style: FilledButton.styleFrom(
                          backgroundColor: _kRed,
                          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                        ),
                        icon: const Icon(Icons.check_rounded),
                        label: const Text('SAVE ALARM', style: TextStyle(fontWeight: FontWeight.w900, letterSpacing: 1.1)),
                        onPressed: () => Navigator.pop(ctx, true),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          );
        },
      ),
    );

    if (saved == true) {
      await NativeBridge.saveAlarm(
        WakeAlarmItem(
          id: existing?.id ?? 0,
          hour: selectedTime.hour,
          minute: selectedTime.minute,
          label: labelCtrl.text.trim().isEmpty ? 'Alarm' : labelCtrl.text.trim(),
          enabled: true,
          repeatDays: days.toList()..sort(),
          ringtoneUri: ringtoneUri,
          ringtoneTitle: ringtoneTitle,
          vibrate: vibrate,
          snoozeMinutes: snoozeMin,
        ),
      );
      await _load();
    }
    labelCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0A0A0D),
      floatingActionButton: FloatingActionButton.extended(
        backgroundColor: _kRed,
        foregroundColor: Colors.white,
        icon: const Icon(Icons.add_alarm_rounded),
        label: const Text('NEW ALARM', style: TextStyle(fontWeight: FontWeight.w900, letterSpacing: 1.0)),
        onPressed: () => _openEditor(),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator(color: _kRed))
          : ListView(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 92),
              children: [
                // DND Override Status Banner
                Container(
                  padding: const EdgeInsets.all(12),
                  margin: const EdgeInsets.only(bottom: 14),
                  decoration: BoxDecoration(
                    color: _kCard,
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(
                      color: _perms.dndAccess
                          ? const Color(0xFF22C55E).withValues(alpha: 0.45)
                          : _kRed.withValues(alpha: 0.45),
                    ),
                  ),
                  child: Row(
                    children: [
                      Icon(
                        _perms.dndAccess ? Icons.volume_up_rounded : Icons.notifications_off_outlined,
                        color: _perms.dndAccess ? const Color(0xFF22C55E) : _kRed,
                        size: 20,
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          _perms.dndAccess
                              ? 'Max Volume + DND Bypass ready (rings loud even after Screen Rest).'
                              : 'Enable DND Override so alarms ring at full volume even during Do Not Disturb.',
                          style: const TextStyle(color: Colors.white70, fontSize: 11.5),
                        ),
                      ),
                      if (!_perms.dndAccess) ...[
                        const SizedBox(width: 8),
                        TextButton(
                          onPressed: () async {
                            await NativeBridge.requestDndAccess();
                          },
                          child: const Text('ENABLE', style: TextStyle(color: _kRed, fontWeight: FontWeight.w900, fontSize: 11)),
                        ),
                      ],
                    ],
                  ),
                ),

                if (_alarms.isEmpty)
                  Container(
                    padding: const EdgeInsets.symmetric(vertical: 42, horizontal: 20),
                    decoration: BoxDecoration(
                      color: _kCard,
                      borderRadius: BorderRadius.circular(16),
                      border: Border.all(color: _kBorder),
                    ),
                    child: const Column(
                      children: [
                        Icon(Icons.alarm_off_rounded, color: Colors.white24, size: 42),
                        SizedBox(height: 10),
                        Text('No Wake-Up Alarms Yet', style: TextStyle(color: Colors.white, fontWeight: FontWeight.w800, fontSize: 15)),
                        SizedBox(height: 4),
                        Text(
                          'Tap "NEW ALARM" to set a loud wake-up alarm with custom ringtone, vibration, and DND override.',
                          textAlign: TextAlign.center,
                          style: TextStyle(color: Colors.white54, fontSize: 12),
                        ),
                      ],
                    ),
                  )
                else
                  ..._alarms.map((a) => Container(
                        margin: const EdgeInsets.only(bottom: 10),
                        decoration: BoxDecoration(
                          color: _kCard,
                          borderRadius: BorderRadius.circular(16),
                          border: Border.all(
                            color: a.enabled ? _kRed.withValues(alpha: 0.4) : _kBorder,
                          ),
                        ),
                        child: InkWell(
                          borderRadius: BorderRadius.circular(16),
                          onTap: () => _openEditor(a),
                          child: Padding(
                            padding: const EdgeInsets.fromLTRB(16, 12, 10, 12),
                            child: Row(
                              children: [
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        a.formattedTime,
                                        style: TextStyle(
                                          color: a.enabled ? Colors.white : Colors.white38,
                                          fontSize: 28,
                                          fontWeight: FontWeight.w900,
                                        ),
                                      ),
                                      const SizedBox(height: 2),
                                      Text(
                                        '${a.label} • ${a.repeatSummary}',
                                        style: TextStyle(
                                          color: a.enabled ? Colors.white70 : Colors.white30,
                                          fontSize: 12.5,
                                          fontWeight: FontWeight.w600,
                                        ),
                                      ),
                                      const SizedBox(height: 4),
                                      Row(
                                        children: [
                                          const Icon(Icons.music_note_rounded, size: 12, color: _kRed),
                                          const SizedBox(width: 4),
                                          Flexible(
                                            child: Text(
                                              a.ringtoneTitle,
                                              style: const TextStyle(color: Colors.white54, fontSize: 11),
                                              overflow: TextOverflow.ellipsis,
                                            ),
                                          ),
                                          if (a.vibrate) ...[
                                            const SizedBox(width: 8),
                                            const Icon(Icons.vibration_rounded, size: 12, color: Colors.white54),
                                          ],
                                        ],
                                      ),
                                    ],
                                  ),
                                ),
                                Switch(
                                  value: a.enabled,
                                  activeThumbColor: _kRed,
                                  onChanged: (v) async {
                                    await NativeBridge.toggleAlarm(a.id, v);
                                    await _load();
                                  },
                                ),
                                IconButton(
                                  icon: const Icon(Icons.delete_outline, color: Colors.white38, size: 20),
                                  onPressed: () async {
                                    await NativeBridge.deleteAlarm(a.id);
                                    await _load();
                                  },
                                ),
                              ],
                            ),
                          ),
                        ),
                      )),
              ],
            ),
    );
  }
}
