import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:pps_smart_english/features/auth/login_screen.dart';
import 'package:pps_smart_english/features/auth/validators.dart';

Widget _app() => const ProviderScope(child: MaterialApp(home: LoginScreen()));

void main() {
  testWidgets('để trống thì báo lỗi, không gọi mạng', (tester) async {
    await tester.pumpWidget(_app());
    await tester.tap(find.widgetWithText(FilledButton, 'Đăng nhập'));
    await tester.pump();

    expect(find.text('Vui lòng nhập tên đăng nhập hoặc email'), findsOneWidget);
    expect(find.text('Vui lòng nhập mật khẩu'), findsOneWidget);
  });

  testWidgets('nhận tên đăng nhập không có email', (tester) async {
    await tester.pumpWidget(_app());
    await tester.enterText(
      find.widgetWithText(TextFormField, 'Tên đăng nhập hoặc email'),
      'an.nguyen',
    );
    await tester.tap(find.widgetWithText(FilledButton, 'Đăng nhập'));
    await tester.pump();

    expect(find.text('Vui lòng nhập tên đăng nhập hoặc email'), findsNothing);
  });

  test('luật tên đăng nhập giống backend (D-208)', () {
    expect(validateUsername('An.Nguyen'), isNull);
    expect(validateUsername('ab'), isNotNull);
    expect(validateUsername('_an'), isNotNull);
    expect(validateUsername('an@x'), isNotNull);
    expect(validateOptionalEmail(''), isNull);
    expect(validateOptionalEmail('abc'), 'Email không hợp lệ');
  });
}
