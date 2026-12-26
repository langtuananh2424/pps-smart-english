package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.config.RetentionProperties.Title;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** FR-RET-02: tra danh hiệu theo tổng XP từ bảng ngưỡng cấu hình (app.retention.titles). */
@Component
public class TitleLadder {

    /** current: danh hiệu đang giữ; next: danh hiệu kế, null khi đã cao nhất. */
    public record Rung(Title current, Title next) {}

    private final List<Title> titles;

    TitleLadder(RetentionProperties props) {
        this.titles = props.titles().stream().sorted(Comparator.comparingLong(Title::minXp)).toList();
    }

    public Rung at(long xp) {
        Title current = titles.get(0);
        for (Title t : titles) {
            if (xp < t.minXp()) {
                return new Rung(current, t);
            }
            current = t;
        }
        return new Rung(current, null);
    }
}
