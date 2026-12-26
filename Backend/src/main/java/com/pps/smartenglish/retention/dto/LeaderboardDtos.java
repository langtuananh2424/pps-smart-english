package com.pps.smartenglish.retention.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

/** HV-GAME-08: bảng xếp hạng XP tuần. Chỉ có XP, không có điểm thi hay điểm bài. */
public final class LeaderboardDtos {

    private LeaderboardDtos() {}

    /** name là tên hiển thị, hoặc nhãn ẩn danh khi người đó chọn ẩn tên; title null khi ẩn tên. */
    public record Entry(int rank, String name, String title, long weekXp, boolean me) {}

    /** rank null khi tuần này chưa có XP hoặc không thuộc phạm vi xếp hạng. */
    public record Me(Integer rank, long weekXp, boolean hidden) {}

    /** scope ALL (toàn hệ thống) hoặc CLASS; weekStart..weekEnd là thứ Hai..Chủ nhật theo giờ Việt Nam. */
    public record LeaderboardResponse(String scope, Long classId, LocalDate weekStart, LocalDate weekEnd,
                                      List<Entry> entries, Me me, List<ClassOption> classes) {}

    public record ClassOption(long id, String name) {}

    public record VisibilityRequest(@NotNull(message = "{required}") Boolean hidden) {}
}
