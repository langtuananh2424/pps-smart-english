package com.pps.smartenglish.exercise.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** D-133 (FR-ADM-02): nhóm câu hỏi dùng chung bài đọc. Chỉ CMS ghi; học viên đọc qua BankResponse.GroupView. */
public final class QuestionGroupDtos {

    private QuestionGroupDtos() {}

    /** audioAssetId: audio READY của part (D-135); transcriptHtml: script của part, chỉ dùng cho Nghe ép (FR-EX-10). */
    public record CreateGroup(@Size(max = 200, message = "{text_max}") String title, @Size(max = 300, message = "{text_max}") String instruction,
                              @Size(max = 100000, message = "{text_max}") String passageHtml, @Min(value = 0, message = "{question_value_min}") Integer sortOrder, Long audioAssetId,
                              @Size(max = 100000, message = "{text_max}") String transcriptHtml,
                              Long videoAssetId, @Size(max = 300, message = "{text_max}") String videoYoutube,
                              /** D-159: thời lượng video YouTube (giây), bắt buộc khi nhóm có câu trắc nghiệm làm quiz video. */
                              Integer videoDurationSec,
                              /** D-154: bố cục dùng chung của dạng câu; xem LayoutValidator. */
                              JsonNode layout,
                              /** D-182: gắn vào Phần (cùng bộ, một cấp); null = nhóm cấp trên. */
                              Long partId,
                              /** D-182: số lần nghe riêng của Phần (> 0); null = theo bộ. */
                              @Min(value = 1, message = "{question_value_min}") Integer playLimit) {}

    /** null = giữ nguyên; chuỗi rỗng/chỉ khoảng trắng = xóa trường (title, instruction, passageHtml). */
    public record PatchGroup(@Size(max = 200, message = "{text_max}") String title, @Size(max = 300, message = "{text_max}") String instruction,
                             @Size(max = 100000, message = "{text_max}") String passageHtml, @Min(value = 0, message = "{question_value_min}") Integer sortOrder,
                             /** Vắng mặt = giữ; JSON null = gỡ audio; số = đổi audio (cùng quy ước với groupId của câu hỏi). */
                             JsonNode audioAssetId, @Size(max = 100000, message = "{text_max}") String transcriptHtml,
                             /** D-156, cùng quy ước với audioAssetId; videoYoutube là mã hoặc URL YouTube. */
                             JsonNode videoAssetId, JsonNode videoYoutube,
                             /** Cùng quy ước: vắng = giữ, null = xóa, số = đặt. */
                             JsonNode videoDurationSec,
                             /** Vắng mặt = giữ; JSON null = gỡ layout (không được khi còn câu dùng layout); object = đặt lại. */
                             JsonNode layout,
                             /** D-182, cùng quy ước: vắng = giữ, null = tách khỏi Phần, số = gắn vào Phần. */
                             JsonNode partId,
                             /** D-182, cùng quy ước: vắng = giữ, null = theo bộ, số > 0 = đặt. */
                             JsonNode playLimit) {}

    public record GroupView(Long id, Long bankId, int sortOrder, String title, String instruction, String passageHtml,
                            Long audioAssetId, Integer audioDurationMs, String transcriptHtml,
                            Long videoAssetId, String videoYoutubeId, Integer videoDurationSec, JsonNode layout,
                            Long partId, Integer playLimit,
                            /** D-248: link ký có hạn để xem video tải lên ngay trong CMS (đặt mốc Clip phản xạ); null nếu không có. */
                            String videoUrl) {}
}
