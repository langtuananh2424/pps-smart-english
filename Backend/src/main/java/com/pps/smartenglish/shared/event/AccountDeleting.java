package com.pps.smartenglish.shared.event;

/**
 * Sắp xóa tài khoản, phát trong cùng transaction và trước khi khóa dòng user: module nào cần khóa dòng của mình khi dọn
 * (lớp học) thì khóa ngay ở đây, vì thứ tự khóa chung là lớp rồi tới user. Việc xóa có thể vẫn bị từ chối sau đó.
 */
public record AccountDeleting(long userId) {}
