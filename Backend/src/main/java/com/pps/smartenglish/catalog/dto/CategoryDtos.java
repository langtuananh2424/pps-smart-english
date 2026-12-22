package com.pps.smartenglish.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** D-228: danh mục khóa. PATCH: trường null giữ nguyên. */
public final class CategoryDtos {

    private CategoryDtos() {}

    public record CreateCategory(@NotBlank @Size(max = 60) String name, @Min(0) @Max(10000) Integer sortOrder) {}

    public record PatchCategory(
            @Size(max = 60) @Pattern(regexp = ".*\\S.*", message = "Không được để trống") String name,
            @Min(0) @Max(10000) Integer sortOrder) {}

    /** courseCount: mọi khóa kể cả bản nháp; danh mục còn khóa thì không xóa được. */
    public record CategoryView(Long id, String name, int sortOrder, long courseCount) {}

    /** Danh mục gắn trên thẻ khóa công khai; web lấy sortOrder để xếp các nút lọc. */
    public record CategoryRef(Long id, String name, int sortOrder) {}
}
