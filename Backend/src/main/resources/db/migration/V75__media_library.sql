-- PR 7d (FR-ADM-02, D-204 Q1, bulk-import-spec mục 5): thư viện media.
-- original_name: tên file gốc người soạn tải lên (hoặc tên đặt cho link) để tìm trong thư viện.
-- source_url: link ngoài đã được máy chủ tải về một lần (chỉ để tra nguồn, không bao giờ tải lại).
-- kind YOUTUBE: link YouTube lưu như video nhóm (D-156), không có file trong kho, luôn READY.
-- Chỉ thêm cột null được và nới CHECK, không backfill, nên deploy rolling an toàn.
ALTER TABLE media_assets ADD COLUMN original_name varchar(255);
ALTER TABLE media_assets ADD COLUMN source_url varchar(2000);
ALTER TABLE media_assets ADD COLUMN youtube_id varchar(11);

ALTER TABLE media_assets DROP CONSTRAINT ck_media_assets_kind;
ALTER TABLE media_assets ADD CONSTRAINT ck_media_assets_kind CHECK (kind IN ('IMAGE', 'AUDIO', 'VIDEO', 'YOUTUBE'));
ALTER TABLE media_assets ADD CONSTRAINT ck_media_assets_youtube
    CHECK ((kind = 'YOUTUBE') = (youtube_id IS NOT NULL));

-- Thư viện chỉ liệt kê bản READY, mới nhất trước, lọc theo loại.
CREATE INDEX idx_media_assets_library ON media_assets (kind, id DESC) WHERE status = 'READY';
