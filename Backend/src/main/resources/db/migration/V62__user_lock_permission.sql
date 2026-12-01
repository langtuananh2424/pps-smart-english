-- FR-ADM-07, D-184: khóa/mở khóa tài khoản (học viên và nhân sự). Chỉ role Admin, không gán Hỗ trợ.
INSERT INTO permissions (code, module, description) VALUES
    ('user.lock', 'user', 'Xem danh sách tài khoản, khóa (bắt buộc lý do) và mở khóa tài khoản học viên và nhân sự');

INSERT INTO role_permissions (role_id, permission_id)
    SELECT r.id, p.id
    FROM (VALUES ('ADMIN', 'user.lock')) AS m(role_code, perm_code)
    JOIN roles r ON r.code = m.role_code
    JOIN permissions p ON p.code = m.perm_code;
