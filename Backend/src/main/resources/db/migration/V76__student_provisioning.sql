-- FR-CLS-08, FR-AUTH-04, D-206: giáo vụ cấp tài khoản học viên trường liên kết.
-- setup_pending: tài khoản do giáo vụ cấp, chưa tự đặt mật khẩu và chấp thuận điều khoản thì chưa học được.
-- temp_password_expires_at: hạn của mật khẩu tạm (null khi giao bằng email mời hoặc đã thiết lập).
ALTER TABLE users ADD COLUMN setup_pending boolean NOT NULL DEFAULT false;
ALTER TABLE users ADD COLUMN temp_password_expires_at timestamp with time zone;

INSERT INTO permissions (code, module, description) VALUES
    ('student.provision', 'student', 'Cấp tài khoản, cấp khóa và xếp lớp cho học viên trường liên kết');

INSERT INTO role_permissions (role_id, permission_id)
    SELECT r.id, p.id
    FROM (VALUES ('ADMIN', 'student.provision'), ('TRAINING_MANAGER', 'student.provision')) AS m(role_code, perm_code)
    JOIN roles r ON r.code = m.role_code
    JOIN permissions p ON p.code = m.perm_code;
