-- FR-COM-08, D-227: khóa mở kèm
ALTER TABLE products ADD COLUMN bonus_choice_max integer NOT NULL DEFAULT 0 CHECK (bonus_choice_max >= 0);

CREATE TABLE product_bonus_courses (
    product_id bigint      NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    course_id  bigint      NOT NULL REFERENCES courses (id),
    kind       varchar(10) NOT NULL CHECK (kind IN ('INCLUDED', 'CHOICE')),
    PRIMARY KEY (product_id, course_id)
);

-- Bản chụp lúc mua: admin đổi cài đặt không đổi quyền lợi của đơn
CREATE TABLE order_item_bonus_courses (
    order_item_id bigint NOT NULL REFERENCES order_items (id) ON DELETE CASCADE,
    course_id     bigint NOT NULL REFERENCES courses (id),
    PRIMARY KEY (order_item_id, course_id)
);

CREATE TABLE enrollment_bonus_grants (
    id             bigserial PRIMARY KEY,
    user_id        bigint NOT NULL REFERENCES users (id),
    course_id      bigint NOT NULL REFERENCES courses (id),
    main_course_id bigint NOT NULL REFERENCES courses (id),
    expires_at     timestamp with time zone, -- null: không giới hạn
    CONSTRAINT uq_bonus_grants UNIQUE (user_id, course_id, main_course_id)
);

-- direct = có quyền do mua/cấp trực tiếp; direct_expires_at null = hạn trực tiếp chính là expires_at (dữ liệu cũ không cần sửa)
ALTER TABLE user_course_enrollments ADD COLUMN direct boolean NOT NULL DEFAULT TRUE;
ALTER TABLE user_course_enrollments ADD COLUMN direct_expires_at timestamp with time zone;
