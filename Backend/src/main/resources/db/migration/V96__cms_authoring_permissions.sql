INSERT INTO permissions (code, module, description)
VALUES ('cms.manage', 'cms', 'Quản lý khóa học, cấp độ, danh mục, bộ tư vấn, đề thi, kiểm tra và quy đổi');

UPDATE permissions
SET description = 'Soạn và xuất bản chủ đề, phần học, bài giảng, bài luyện tập và quản lý media'
WHERE code = 'cms.content';

INSERT INTO role_permissions (role_id, permission_id)
SELECT rp.role_id, new_perm.id
FROM role_permissions rp
JOIN permissions old_perm ON old_perm.id = rp.permission_id AND old_perm.code = 'cms.content'
JOIN permissions new_perm ON new_perm.code = 'cms.manage';

INSERT INTO user_permission_overrides (user_id, permission_id, effect, expires_at, granted_by, created_at)
SELECT o.user_id, new_perm.id, o.effect, o.expires_at, o.granted_by, o.created_at
FROM user_permission_overrides o
JOIN permissions old_perm ON old_perm.id = o.permission_id AND old_perm.code = 'cms.content'
JOIN permissions new_perm ON new_perm.code = 'cms.manage';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code IN ('TEACHER', 'TRAINING_MANAGER') AND p.code = 'cms.content'
ON CONFLICT DO NOTHING;
