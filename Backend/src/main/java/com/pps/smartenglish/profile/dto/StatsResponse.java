package com.pps.smartenglish.profile.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Chỉ số học tập của tôi (FR-RET-01, 02). streakCurrent là 0 khi chuỗi đã đứt (không học hôm qua lẫn hôm nay).
 * nextTitle và nextTitleXp null khi đã ở danh hiệu cao nhất. titleXp: mốc XP của danh hiệu hiện tại, để vẽ thanh tiến độ
 * tới danh hiệu kế (HV-GAME-02). weekDays: các ngày có học trong tuần hiện tại (T2..CN, giờ VN).
 */
public record StatsResponse(long xp, int streakCurrent, int streakBest, LocalDate lastActiveDate, String title, String nextTitle,
                            Long nextTitleXp, boolean activeToday, List<LocalDate> weekDays, long titleXp) {}
