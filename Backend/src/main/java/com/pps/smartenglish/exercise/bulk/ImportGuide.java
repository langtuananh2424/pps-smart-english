package com.pps.smartenglish.exercise.bulk;

import org.springframework.stereotype.Component;

/**
 * Tài liệu markdown hướng dẫn dùng công cụ ngoài để đổi đề Word sang Excel đúng mẫu (D-133). Phần cột sinh từ
 * template nên không bao giờ lệch với file mẫu. Trả qua endpoint thay vì file tĩnh để luôn khớp bản đang chạy.
 */
@Component
public class ImportGuide {

    private final TemplateRegistry templates;
    private final ImportProperties props;

    ImportGuide(TemplateRegistry templates, ImportProperties props) {
        this.templates = templates;
        this.props = props;
    }

    public String markdown() {
        StringBuilder md = new StringBuilder("""
                # Đổi đề Word sang Excel

                Soạn đề trên Word rồi dùng công cụ như ChatGPT hoặc Claude để định dạng bảng theo mẫu, sau đó tải bảng lên mục
                "Nhập hàng loạt". Hệ thống luôn cho xem trước và báo lỗi từng dòng, chưa ghi gì cho tới khi bạn xác nhận; nhập nhầm
                thì hoàn tác được cả lô.

                ## Cách làm

                1. Tải file mẫu Excel: sheet Hướng dẫn giải thích các cột, sheet Phần và Nhóm khai báo phần, nhóm câu (bài đọc, audio),
                   rồi mỗi dạng câu hỏi một sheet kèm vài dòng ví dụ (xóa dòng ví dụ trước khi nhập đề thật).
                2. Mở công cụ, dán nội dung đề từ Word kèm lời nhắn mẫu bên dưới.
                3. Chép bảng kết quả vào đúng sheet của file mẫu (giữ nguyên dòng tiêu đề), lưu .xlsx.
                4. Tải lên, xem trước, sửa lỗi, rồi xác nhận.

                Muốn sửa câu đã có: bấm "Xuất bộ ra Excel", sửa ô cần đổi rồi nhập lại file đó. Câu có Khóa câu trùng câu đã có thì được
                cập nhật, câu không đổi thì bỏ qua; câu cũ chưa có khóa được gán mã Q và số câu khi xuất.

                ## Lời nhắn mẫu

                > Hãy chuyển đề dưới đây thành bảng để dán vào Excel, mỗi câu một dòng, đúng các cột và quy ước ở phần "Cột từng dạng"
                > mà tôi gửi kèm. Chỉ trả bảng (các cột ngăn bằng tab), không giải thích thêm. Ô nào không có dữ liệu thì để trống.
                > Không bịa đáp án: câu nào đề không nêu đáp án thì để trống ô đáp án để tôi tự điền.

                ## Cột từng dạng

                """);
        md.insert(md.indexOf("## Cột từng dạng"), "Giới hạn mỗi lần nhập: không quá " + props.maxRows() + " câu, file tối đa "
                + props.maxFileBytes() / 1024 + " KB (có thể chia nhỏ đề).\n\n");
        md.append("### Cột chung của sheet dạng câu\n\n");
        ExcelColumns.HEAD_NOTES.forEach(n -> md.append("- ").append(n).append('\n'));
        ExcelColumns.TAIL_NOTES.forEach(n -> md.append("- ").append(n).append('\n'));
        md.append("\n### Phần và Nhóm\n\nCột sheet Nhóm: ").append(String.join(" | ", ExcelColumns.groupColumns(false))).append("\n\n");
        ExcelColumns.GROUP_NOTES.forEach(n -> md.append("- ").append(n).append('\n'));
        md.append('\n');
        for (ImportTemplate t : templates.all()) {
            md.append("### ").append(t.label()).append("\n\n").append("Cột: ").append(String.join(" | ", t.columns())).append("\n\n");
            // Cột chung đã giải thích ở trên: chỉ in ghi chú riêng của dạng.
            t.columnNotes().stream().filter(n -> !ExcelColumns.HEAD_NOTES.contains(n) && !ExcelColumns.TAIL_NOTES.contains(n))
                    .forEach(n -> md.append("- ").append(n).append('\n'));
            md.append("\nVí dụ (các ô ngăn bằng ` ; `): ");
            md.append(String.join(" ; ", t.samples().get(0))).append("\n\n");
        }
        md.append("""
                ## Lưu ý

                - Đánh số vị trí từ (cột Cụm, Vị trí từ sai) bắt đầu từ 1.
                - Ô có thẻ HTML được làm sạch như khi soạn tay.
                - Ảnh, audio, video dùng mã media M{số} của file đã tải lên bộ; chưa có mã thì tải file lên trong trình soạn trước.
                - Nhập từ file Word trực tiếp chưa hỗ trợ.
                """);
        return md.toString();
    }
}
