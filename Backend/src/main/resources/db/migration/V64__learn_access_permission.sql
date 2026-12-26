-- FR-ADM-04, D-186: khu Học viên kiểm theo quyền learn.access thay vì theo role. Mặc định STUDENT và ADMIN giữ quyền.
INSERT INTO permissions (code, module, description) VALUES
    ('learn.access', 'learn', 'Dùng khu Học viên: khóa học, bài tập, luyện tập, đơn hàng, hỗ trợ');

INSERT INTO role_permissions (role_id, permission_id)
    SELECT r.id, p.id
    FROM (VALUES ('STUDENT', 'learn.access'), ('ADMIN', 'learn.access')) AS m(role_code, perm_code)
    JOIN roles r ON r.code = m.role_code
    JOIN permissions p ON p.code = m.perm_code;
