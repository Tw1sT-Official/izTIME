import 'package:flutter/material.dart';
import '../services/native_bridge.dart';

class DailyResetsScreen extends StatefulWidget {
  const DailyResetsScreen({super.key});

  @override
  State<DailyResetsScreen> createState() => _DailyResetsScreenState();
}

class _DailyResetsScreenState extends State<DailyResetsScreen> with WidgetsBindingObserver {
  List<ResetTask> _tasks = [];
  List<InstalledAppInfo>? _installedApps;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _loadTasks();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _loadTasks();
    }
  }

  Future<void> _loadTasks() async {
    final tasks = await NativeBridge.getTasks();
    if (!mounted) return;
    setState(() {
      _tasks = tasks;
      _loading = false;
    });
  }

  Future<void> _ensureInstalledApps() async {
    if (_installedApps != null) return;
    final apps = await NativeBridge.getInstalledApps();
    if (!mounted) return;
    setState(() => _installedApps = apps);
  }

  Future<void> _toggleTask(ResetTask task) async {
    await NativeBridge.toggleTask(task.id);
    await _loadTasks();
  }

  Future<void> _confirmDelete(ResetTask task) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        backgroundColor: const Color(0xFF16161B),
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(18),
          side: const BorderSide(color: Color(0xFF2A2A32)),
        ),
        title: const Text('Remove Tracker', style: TextStyle(color: Colors.white, fontWeight: FontWeight.bold)),
        content: Text(
          'Stop tracking daily resets for "${task.appName}"?',
          style: const TextStyle(color: Color(0xFFA1A1AA)),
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
            child: const Text('Remove'),
          ),
        ],
      ),
    );
    if (confirmed == true) {
      await NativeBridge.deleteTask(task.id);
      await _loadTasks();
    }
  }

  Future<void> _openAddOrEditSheet({ResetTask? editing}) async {
    _ensureInstalledApps();

    final nameController = TextEditingController(text: editing?.appName ?? '');
    String selectedPkg = editing?.packageName ?? '';
    TimeOfDay selectedTime = editing != null
        ? TimeOfDay(hour: editing.resetHour, minute: editing.resetMinute)
        : const TimeOfDay(hour: 4, minute: 0);

    await showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      backgroundColor: const Color(0xFF141418),
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
      builder: (ctx) {
        return StatefulBuilder(
          builder: (ctx, setModalState) {
            final query = nameController.text.trim().toLowerCase();
            final allApps = _installedApps ?? [];
            final suggestions = query.isEmpty
                ? <InstalledAppInfo>[]
                : allApps.where((a) => a.name.toLowerCase().contains(query)).take(5).toList();

            return Padding(
              padding: EdgeInsets.only(
                left: 20,
                right: 20,
                top: 20,
                bottom: MediaQuery.of(ctx).viewInsets.bottom + 24,
              ),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Center(
                    child: Container(
                      width: 40,
                      height: 4,
                      decoration: BoxDecoration(
                        color: const Color(0xFF3F3F46),
                        borderRadius: BorderRadius.circular(4),
                      ),
                    ),
                  ),
                  const SizedBox(height: 16),
                  Text(
                    editing == null ? 'Add Daily Reset' : 'Edit Daily Reset',
                    style: const TextStyle(color: Colors.white, fontSize: 19, fontWeight: FontWeight.bold),
                  ),
                  const SizedBox(height: 14),
                  TextField(
                    controller: nameController,
                    style: const TextStyle(color: Colors.white),
                    decoration: InputDecoration(
                      labelText: 'App or Game Name',
                      labelStyle: const TextStyle(color: Color(0xFF9CA3AF)),
                      hintText: 'Search installed apps or type custom...',
                      hintStyle: const TextStyle(color: Color(0xFF52525B)),
                      filled: true,
                      fillColor: const Color(0xFF1E1E24),
                      prefixIcon: const Icon(Icons.search, color: Color(0xFFEF4444)),
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(14),
                        borderSide: BorderSide.none,
                      ),
                    ),
                    onChanged: (_) => setModalState(() {}),
                  ),
                  if (suggestions.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    Container(
                      decoration: BoxDecoration(
                        color: const Color(0xFF1B1B20),
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: const Color(0xFF27272A)),
                      ),
                      child: Column(
                        children: suggestions.map((app) {
                          return ListTile(
                            dense: true,
                            leading: app.iconBytes != null
                                ? ClipRRect(
                                    borderRadius: BorderRadius.circular(6),
                                    child: Image.memory(
                                      app.iconBytes!,
                                      width: 28,
                                      height: 28,
                                      fit: BoxFit.cover,
                                    ),
                                  )
                                : const Icon(Icons.apps, color: Color(0xFFEF4444), size: 24),
                            title: Text(app.name, style: const TextStyle(color: Colors.white, fontSize: 13)),
                            onTap: () {
                              nameController.text = app.name;
                              selectedPkg = app.packageName;
                              setModalState(() {});
                            },
                          );
                        }).toList(),
                      ),
                    ),
                  ],
                  const SizedBox(height: 16),
                  InkWell(
                    borderRadius: BorderRadius.circular(14),
                    onTap: () async {
                      final picked = await showTimePicker(
                        context: ctx,
                        initialTime: selectedTime,
                        builder: (c, child) => Theme(
                          data: ThemeData.dark().copyWith(
                            colorScheme: const ColorScheme.dark(
                              primary: Color(0xFFEF4444),
                              surface: Color(0xFF18181B),
                            ),
                          ),
                          child: child!,
                        ),
                      );
                      if (picked != null) {
                        setModalState(() => selectedTime = picked);
                      }
                    },
                    child: Container(
                      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
                      decoration: BoxDecoration(
                        color: const Color(0xFF1E1E24),
                        borderRadius: BorderRadius.circular(14),
                        border: Border.all(color: const Color(0xFF2C2C34)),
                      ),
                      child: Row(
                        children: [
                          const Icon(Icons.schedule, color: Color(0xFFEF4444)),
                          const SizedBox(width: 12),
                          const Expanded(
                            child: Text(
                              'Daily Reset Time',
                              style: TextStyle(color: Color(0xFFD4D4D8), fontSize: 14),
                            ),
                          ),
                          Text(
                            selectedTime.format(ctx),
                            style: const TextStyle(
                              color: Colors.white,
                              fontSize: 16,
                              fontWeight: FontWeight.bold,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 20),
                  SizedBox(
                    width: double.infinity,
                    height: 50,
                    child: ElevatedButton(
                      style: ElevatedButton.styleFrom(
                        backgroundColor: const Color(0xFFDC2626),
                        foregroundColor: Colors.white,
                        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                      ),
                      onPressed: () async {
                        final name = nameController.text.trim();
                        if (name.isEmpty) return;
                        if (editing == null) {
                          await NativeBridge.addTask(
                            appName: name,
                            packageName: selectedPkg,
                            resetHour: selectedTime.hour,
                            resetMinute: selectedTime.minute,
                          );
                        } else {
                          await NativeBridge.updateTask(
                            id: editing.id,
                            appName: name,
                            packageName: selectedPkg,
                            resetHour: selectedTime.hour,
                            resetMinute: selectedTime.minute,
                          );
                        }
                        if (ctx.mounted) Navigator.pop(ctx);
                        await _loadTasks();
                      },
                      child: Text(
                        editing == null ? 'Save Tracker' : 'Update Tracker',
                        style: const TextStyle(fontSize: 15, fontWeight: FontWeight.bold),
                      ),
                    ),
                  ),
                ],
              ),
            );
          },
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final pendingCount = _tasks.where((t) => !t.isCompleted).length;

    return Scaffold(
      backgroundColor: const Color(0xFF0A0A0D),
      floatingActionButton: FloatingActionButton.extended(
        backgroundColor: const Color(0xFFDC2626),
        foregroundColor: Colors.white,
        onPressed: () => _openAddOrEditSheet(),
        icon: const Icon(Icons.add),
        label: const Text('Add App', style: TextStyle(fontWeight: FontWeight.bold)),
      ),
      body: SafeArea(
        child: Column(
          children: [
            // Header
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 16, 16, 12),
              child: Row(
                children: [
                  Image.asset('assets/icon/iztime_icon.png', width: 32, height: 32),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text(
                          'izTIME!',
                          style: TextStyle(
                            color: Color(0xFFFF3B30),
                            fontSize: 22,
                            fontWeight: FontWeight.w900,
                            letterSpacing: 0.5,
                          ),
                        ),
                        Text(
                          _tasks.isEmpty
                              ? 'Daily Reset Tracker'
                              : pendingCount == 0
                                  ? 'All dailies completed!'
                                  : '$pendingCount pending reset${pendingCount == 1 ? '' : 's'}',
                          style: TextStyle(
                            color: pendingCount == 0 && _tasks.isNotEmpty
                                ? const Color(0xFF34C759)
                                : const Color(0xFF8E8E93),
                            fontSize: 12,
                          ),
                        ),
                      ],
                    ),
                  ),
                  IconButton(
                    tooltip: 'Sync Home Widget',
                    onPressed: () async {
                      await NativeBridge.refreshWidget();
                      await _loadTasks();
                      if (context.mounted) {
                        ScaffoldMessenger.of(context).showSnackBar(
                          const SnackBar(
                            content: Text('Home widget synced'),
                            duration: Duration(seconds: 1),
                          ),
                        );
                      }
                    },
                    icon: const Icon(Icons.sync, color: Color(0xFFA1A1AA)),
                  ),
                ],
              ),
            ),

            // Task list
            Expanded(
              child: _loading
                  ? const Center(child: CircularProgressIndicator(color: Color(0xFFDC2626)))
                  : _tasks.isEmpty
                      ? Center(
                          child: Padding(
                            padding: const EdgeInsets.all(32),
                            child: Column(
                              mainAxisSize: MainAxisSize.min,
                              children: const [
                                Icon(Icons.hourglass_empty_rounded, size: 56, color: Color(0xFF3F3F46)),
                                SizedBox(height: 14),
                                Text(
                                  'No Apps Tracked Yet',
                                  style: TextStyle(color: Colors.white, fontSize: 17, fontWeight: FontWeight.bold),
                                ),
                                SizedBox(height: 6),
                                Text(
                                  'Tap "Add App" to schedule daily reset reminders and live home screen widget tracking.',
                                  textAlign: TextAlign.center,
                                  style: TextStyle(color: Color(0xFF71717A), fontSize: 13),
                                ),
                              ],
                            ),
                          ),
                        )
                      : RefreshIndicator(
                          color: const Color(0xFFDC2626),
                          backgroundColor: const Color(0xFF18181B),
                          onRefresh: _loadTasks,
                          child: ListView.separated(
                            padding: const EdgeInsets.fromLTRB(16, 4, 16, 96),
                            itemCount: _tasks.length,
                            separatorBuilder: (_, _) => const SizedBox(height: 10),
                            itemBuilder: (ctx, i) {
                              final task = _tasks[i];
                              return _buildTaskCard(task);
                            },
                          ),
                        ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildTaskCard(ResetTask task) {
    final mins = task.minutesUntilReset;
    Color badgeBg;
    Color badgeFg;
    if (task.isCompleted) {
      badgeBg = const Color(0xFF222226);
      badgeFg = const Color(0xFF71717A);
    } else if (mins <= 60) {
      badgeBg = const Color(0xFF451A1A);
      badgeFg = const Color(0xFFFF453A);
    } else if (mins <= 180) {
      badgeBg = const Color(0xFF3E2D12);
      badgeFg = const Color(0xFFFF9F0A);
    } else {
      badgeBg = const Color(0xFF222228);
      badgeFg = const Color(0xFFE4E4E7);
    }

    return InkWell(
      borderRadius: BorderRadius.circular(16),
      onTap: () => _toggleTask(task),
      onLongPress: () => _openAddOrEditSheet(editing: task),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
        decoration: BoxDecoration(
          color: const Color(0xFF141418),
          borderRadius: BorderRadius.circular(16),
          border: Border.all(
            color: task.isCompleted ? const Color(0xFF1F1F24) : const Color(0xFF27272F),
          ),
        ),
        child: Row(
          children: [
            // Strictly uniform 38x38 icon
            SizedBox(
              width: 38,
              height: 38,
              child: task.iconBytes != null
                  ? ClipRRect(
                      borderRadius: BorderRadius.circular(9),
                      child: Opacity(
                        opacity: task.isCompleted ? 0.45 : 1.0,
                        child: Image.memory(
                          task.iconBytes!,
                          width: 38,
                          height: 38,
                          fit: BoxFit.cover,
                        ),
                      ),
                    )
                  : Container(
                      decoration: BoxDecoration(
                        color: const Color(0xFF24242B),
                        borderRadius: BorderRadius.circular(9),
                      ),
                      alignment: Alignment.center,
                      child: Text(
                        task.appName.isNotEmpty ? task.appName[0].toUpperCase() : '•',
                        style: const TextStyle(color: Color(0xFFFF3B30), fontWeight: FontWeight.bold),
                      ),
                    ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    task.appName,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(
                      color: task.isCompleted ? const Color(0xFF636366) : Colors.white,
                      fontSize: 15,
                      fontWeight: FontWeight.w700,
                      decoration: task.isCompleted ? TextDecoration.lineThrough : TextDecoration.none,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    'Resets daily at ${task.formattedResetTime}',
                    style: TextStyle(
                      color: task.isCompleted ? const Color(0xFF52525B) : const Color(0xFF9CA3AF),
                      fontSize: 12,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 8),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
              decoration: BoxDecoration(
                color: badgeBg,
                borderRadius: BorderRadius.circular(8),
              ),
              child: Text(
                task.urgencyLabel,
                style: TextStyle(color: badgeFg, fontSize: 11, fontWeight: FontWeight.bold),
              ),
            ),
            IconButton(
              icon: const Icon(Icons.delete_outline, color: Color(0xFF71717A), size: 20),
              onPressed: () => _confirmDelete(task),
              visualDensity: VisualDensity.compact,
            ),
          ],
        ),
      ),
    );
  }
}
