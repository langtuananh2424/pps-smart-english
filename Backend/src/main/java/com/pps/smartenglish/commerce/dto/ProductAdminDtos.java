package com.pps.smartenglish.commerce.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** FR-COM-07: quản lý gói bán và mức thời hạn (D-127). */
public final class ProductAdminDtos {

    private ProductAdminDtos() {}

    /** LEVEL: đúng một levelId và accessDays. AI_ADDON: aiQuota, không levelIds, không accessDays. */
    public record Create(
            @NotNull(message = "{required}") @Pattern(regexp = "LEVEL|AI_ADDON", message = "{product_type_invalid}") String type,
            @NotBlank(message = "{required}") @Size(max = 200, message = "{text_max}") String name,
            @NotNull(message = "{required}") @Min(value = 0, message = "{not_negative}") Long priceVnd,
            @Min(value = 1, message = "{access_days_min}") Integer accessDays,
            @Min(value = 0, message = "{not_negative}") Integer aiQuota,
            List<Long> levelIds) {}

    /** Trường vắng mặt (null) giữ nguyên. Đổi accessDays, aiQuota chỉ được khi chưa có đơn hoặc link dùng gói. */
    public record Patch(
            @Size(max = 200, message = "{text_max}") String name,
            @Min(value = 0, message = "{not_negative}") Long priceVnd,
            @Min(value = 1, message = "{access_days_min}") Integer accessDays,
            @Min(value = 0, message = "{not_negative}") Integer aiQuota,
            @Pattern(regexp = "ACTIVE|INACTIVE", message = "{product_status_invalid}") String status) {}

    /** inUse: đã có đơn hoặc link dùng gói, nên không đổi được thời hạn và lượt AI. */
    public record View(Long id, String type, String name, long priceVnd, Integer accessDays, Integer aiQuota, String status,
                       List<Long> levelIds, boolean inUse, List<Long> includedCourseIds, List<Long> choiceCourseIds, int choiceMax) {}

    /** FR-COM-08: thay toàn bộ khóa mở kèm của gói; không có khóa cho chọn thì choiceMax = 0. */
    public record Bonus(
            @NotNull(message = "{required}") @Size(max = 50, message = "{bonus_courses_max}") List<@NotNull(message = "{item_null}") Long> includedCourseIds,
            @NotNull(message = "{required}") @Size(max = 50, message = "{bonus_courses_max}") List<@NotNull(message = "{item_null}") Long> choiceCourseIds,
            @NotNull(message = "{required}") @Min(value = 0, message = "{not_negative}") Integer choiceMax) {}

    /**
     * Level chọn được khi tạo gói khóa học, kèm khóa và lượt AI định kỳ của khóa (D-31, cấu hình ở CMS khóa) để người
     * cấu hình giá thấy quyền lợi đi kèm mà không cần quyền CMS.
     */
    public record LevelOption(Long levelId, String levelTitle, String levelStatus, Long courseId, String courseTitle,
                              String courseStatus, String aiPeriod, int aiPeriodQuota, String deliveryMode) {}
}
