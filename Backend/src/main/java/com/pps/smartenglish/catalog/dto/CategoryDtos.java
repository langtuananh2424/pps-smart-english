package com.pps.smartenglish.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** D-228: danh mục khóa. PATCH: trường null giữ nguyên. */
public final class CategoryDtos {

    private CategoryDtos() {}

    public record CreateCategory(@NotBlank(message = "{not_blank}") @Size(max = 60, message = "{text_max}") String name,
            @Min(value = 0, message = "{number_min}") @Max(value = 10000, message = "{number_max}") Integer sortOrder) {}

    public record PatchCategory(
            @Size(max = 60, message = "{text_max}") @Pattern(regexp = ".*\\S.*", message = "{not_blank}") String name,
            @Min(value = 0, message = "{number_min}") @Max(value = 10000, message = "{number_max}") Integer sortOrder) {}

    /** courseCount: mọi khóa kể cả bản nháp; danh mục còn khóa thì không xóa được. */
    public record CategoryView(Long id, String name, int sortOrder, long courseCount) {}

    /** Danh mục gắn trên thẻ khóa công khai; web lấy sortOrder để xếp các nút lọc. */
    public record CategoryRef(Long id, String name, int sortOrder) {}
}
