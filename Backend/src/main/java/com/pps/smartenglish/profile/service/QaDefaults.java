package com.pps.smartenglish.profile.service;

import com.pps.smartenglish.profile.dto.QaContentDtos.OptionText;
import com.pps.smartenglish.profile.dto.QaContentDtos.QaContent;
import com.pps.smartenglish.profile.dto.QaContentDtos.StepText;
import java.util.List;

/** Bản Q&A mặc định (D-55), trùng chữ web dùng trước #130. Dùng khi chưa sửa trong CMS hoặc khi khôi phục. */
final class QaDefaults {

    private QaDefaults() {}

    static final QaContent CONTENT = new QaContent(
            List.of(
                    new StepText("Trình độ", "Trình độ tiếng Anh hiện tại của bạn?", "Chọn mức gần đúng nhất, không cần chính xác."),
                    new StepText("Mục tiêu", "Bạn học tiếng Anh để làm gì?", "Chọn tối đa 2 mục. Bạn đổi lại được bất cứ lúc nào."),
                    new StepText("Band mục tiêu", "Bạn muốn đạt band IELTS bao nhiêu?", "Chọn band bạn muốn chạm tới."),
                    new StepText("Thời gian & kỹ năng", "Bạn học được bao lâu mỗi tuần?", "Cam dùng thông tin này để chọn nhịp học vừa sức.")),
            List.of(
                    opt("MAT_GOC", "Mất gốc", "Chưa nắm được ngữ pháp và từ vựng cơ bản"),
                    opt("CO_BAN", "Cơ bản", "Hiểu câu đơn giản, còn lúng túng khi giao tiếp"),
                    opt("TRUNG_CAP", "Trung cấp", "Dùng được trong tình huống quen, còn sai nhiều"),
                    opt("KHA", "Khá", "Dùng khá thoải mái, muốn nâng band lên cao")),
            List.of(
                    opt("IELTS_CERT", "Thi chứng chỉ IELTS", "Từ mất gốc đến band 8.0"),
                    opt("STUDY_ABROAD", "Du học", "Chuẩn bị điều kiện tiếng Anh để đi học"),
                    opt("WORK", "Công việc", "Dùng tiếng Anh trong công việc hằng ngày"),
                    opt("SCHOOL", "Học tốt ở trường", "Bám sát chương trình, cải thiện điểm số"),
                    opt("UNSURE", "Chưa rõ, để Cam gợi ý", "Cam sẽ chọn lộ trình cân bằng cho bạn")),
            List.of(
                    opt("LT3", "Dưới 3 giờ", "Vài buổi ngắn mỗi tuần"),
                    opt("H3_5", "3–5 giờ", "Đều đặn khoảng 30–45 phút mỗi ngày"),
                    opt("H5_10", "5–10 giờ", "Tập trung, tiến bộ nhanh"),
                    opt("GT10", "Trên 10 giờ", "Học chuyên sâu, về đích sớm")),
            List.of(
                    opt("LISTENING", "Nghe", "Nghe hiểu bài nói tự nhiên"),
                    opt("SPEAKING", "Nói", "Nói trôi chảy, phát âm rõ"),
                    opt("READING", "Đọc", "Đọc nhanh, nắm ý chính"),
                    opt("WRITING", "Viết", "Viết mạch lạc, đúng ngữ pháp")));

    private static OptionText opt(String code, String label, String description) {
        return new OptionText(code, label, description, true);
    }
}
