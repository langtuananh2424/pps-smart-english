-- FR-EX-04/05/10. Tệp gốc trong Backend/demo-media, nạp vào bucket riêng của môi trường dev.
-- Tài khoản khóa, không có mật khẩu, chỉ đứng tên tài nguyên kể cả khi DB chưa có quản trị viên.
INSERT INTO users (email, status) VALUES ('curriculum-media@demo.invalid', 'LOCKED')
ON CONFLICT (email) DO NOTHING;

INSERT INTO media_assets (kind, status, storage_key, mime, size_bytes, width, height, duration_ms, uploaded_by)
SELECT a.kind, 'READY', 'demo/pps-curriculum/' || a.name, a.mime, a.bytes, a.width, a.height,
       a.duration_ms, u.id
FROM (VALUES
    ('dictation.mp3',         'AUDIO', 'audio/mpeg',  32876, NULL, NULL,  4019),
    ('garden-tour.mp3',       'AUDIO', 'audio/mpeg', 203948, NULL, NULL, 25402),
    ('station-message.mp3',   'AUDIO', 'audio/mpeg', 175340, NULL, NULL, 21827),
    ('station-listening.mp4', 'VIDEO', 'video/mp4',  227365,  960,  540, 28750),
    ('garden-plan.webp',      'IMAGE', 'image/webp',   1890,  960,  540,  NULL),
    ('station-board.webp',    'IMAGE', 'image/webp',   6288,  960,  540,  NULL),
    ('travel-options.webp',   'IMAGE', 'image/webp',   5862,  960,  540,  NULL),
    ('travel-connectives.mp4','VIDEO', 'video/mp4',  228705,  960,  540, 28250),
    ('travel-reflex.mp4',     'VIDEO', 'video/mp4',  309247,  960,  540, 38583)
) AS a(name, kind, mime, bytes, width, height, duration_ms)
JOIN users u ON u.email = 'curriculum-media@demo.invalid' AND u.status = 'LOCKED'
ON CONFLICT (storage_key) DO NOTHING;
