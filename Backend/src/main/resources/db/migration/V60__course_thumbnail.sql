-- Ảnh bìa khóa học lưu qua kho media (MinIO, D-134).
ALTER TABLE courses
    ADD COLUMN thumbnail_asset_id bigint REFERENCES media_assets (id);
