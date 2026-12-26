package com.pps.smartenglish.shared.event;

/**
 * Phát trong transaction học viên tự xóa tài khoản (soft delete). Module khác lắng nghe để dọn phần của mình
 * (rút khỏi lớp đang học, gỡ thiết bị nhận thông báo đẩy), nên auth không phải biết các module đó.
 * Lỗi ở người nghe làm rollback cả thao tác xóa.
 */
public record AccountDeleted(long userId) {}
