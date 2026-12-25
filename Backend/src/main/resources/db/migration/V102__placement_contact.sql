-- D-262, FR-TEST-01, FR-ADM-06: họ tên, số điện thoại của người làm bài đầu vào. Cho phép trống vì lượt cũ không có.
ALTER TABLE placement_attempts ADD COLUMN full_name varchar(100);
ALTER TABLE placement_attempts ADD COLUMN phone varchar(15);

INSERT INTO permissions (code, module, description) VALUES
    ('placement.grade', 'placement', 'Chấm Viết, Nói đầu vào và xem kết quả đầu vào');

INSERT INTO role_permissions (role_id, permission_id)
    SELECT r.id, p.id
    FROM (VALUES ('ADMIN', 'placement.grade'), ('TEACHER', 'placement.grade')) AS m(role_code, perm_code)
    JOIN roles r ON r.code = m.role_code
    JOIN permissions p ON p.code = m.perm_code;
