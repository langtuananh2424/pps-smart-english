CREATE TABLE notification_opt_outs (
    user_id   bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    group_key varchar(30) NOT NULL,
    PRIMARY KEY (user_id, group_key)
);
