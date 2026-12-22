import 'package:flutter_test/flutter_test.dart';
import 'package:iz_time/main.dart';

void main() {
  testWidgets('izTIME! smoke test', (WidgetTester tester) async {
    await tester.pumpWidget(const IzTimeApp(showSplash: false));
    expect(find.text('Resets'), findsOneWidget);
    expect(find.text('Alarms'), findsOneWidget);
  });
}
