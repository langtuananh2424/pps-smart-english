package com.pps.smartenglish.retention.repository;

import com.pps.smartenglish.retention.domain.NotificationGroup;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationSettingsRepository {

    private final JdbcTemplate jdbc;

    NotificationSettingsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> disabledGroups(long userId) {
        return jdbc.queryForList("select group_key from notification_opt_outs where user_id = ?", String.class, userId);
    }

    public void enable(long userId, NotificationGroup group) {
        jdbc.update("delete from notification_opt_outs where user_id = ? and group_key = ?", userId, group.name());
    }

    public void disable(long userId, NotificationGroup group) {
        jdbc.update("insert into notification_opt_outs (user_id, group_key) values (?, ?) on conflict (user_id, group_key) do nothing",
                userId, group.name());
    }
}
