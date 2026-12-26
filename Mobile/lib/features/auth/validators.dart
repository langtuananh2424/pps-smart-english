import 'dart:convert';

// Luật và câu chữ theo Web/src/auth/schemas.ts.
final _emailRe = RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$');

// D-208: email không bắt buộc khi đăng ký.
String? validateOptionalEmail(String? v) {
  final s = (v ?? '').trim();
  if (s.isEmpty) return null;
  return _emailRe.hasMatch(s) ? null : 'Email không hợp lệ';
}

// Cùng luật với backend (Usernames.REGEX), không phân biệt hoa thường.
final _usernameRe = RegExp(r'^[a-z0-9][a-z0-9._]{2,29}$');
const usernameRule =
    '3–30 ký tự: chữ không dấu, số, dấu chấm hoặc gạch dưới, bắt đầu bằng chữ hoặc số';

String? validateUsername(String? v) {
  final s = (v ?? '').trim().toLowerCase();
  if (s.isEmpty) return 'Vui lòng nhập tên đăng nhập';
  return _usernameRe.hasMatch(s) ? null : 'Tên đăng nhập gồm $usernameRule';
}

// Ô đăng nhập nhận tên đăng nhập hoặc email.
String? validateIdentifier(String? v) =>
    (v ?? '').trim().isEmpty ? 'Vui lòng nhập tên đăng nhập hoặc email' : null;

String? validateRequiredPassword(String? v) =>
    (v ?? '').isEmpty ? 'Vui lòng nhập mật khẩu' : null;

// Backend: tối thiểu 8 ký tự, tối đa 72 byte UTF-8 (giới hạn BCrypt).
String? validateNewPassword(String? v) {
  final s = v ?? '';
  if (s.length < 8) return 'Mật khẩu tối thiểu 8 ký tự';
  if (utf8.encode(s).length > 72) return 'Mật khẩu tối đa 72 byte';
  return null;
}

String? validateDisplayName(String? v) {
  final s = (v ?? '').trim();
  if (s.isEmpty) return 'Vui lòng nhập tên hiển thị';
  return s.length > 100 ? 'Tên hiển thị tối đa 100 ký tự' : null;
}

String? Function(String?) validateConfirm(String Function() password) =>
    (v) {
      if ((v ?? '').isEmpty) return 'Vui lòng nhập lại mật khẩu';
      return v == password() ? null : 'Mật khẩu nhập lại không khớp';
    };
