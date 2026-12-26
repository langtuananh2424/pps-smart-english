# Chuẩn hóa dạng câu hỏi (D-193, chủ dự án duyệt 2026-12-04)

Nguồn: rà soát 42 giá trị `QuestionType` (working tree sau D-192). Tài liệu phái sinh; lệch PRD/SRS thì PRD/SRS đúng.

## 1. Vấn đề

- Mỗi dạng có tới 4 tên ở 4 nơi: màn học viên (`exercises/format.ts`), CMS (`admin/cms/questions/types.ts`), sheet import (`exercise/bulk/*Templates.java`), tài liệu. Ví dụ `FILL_TEXT`: "Điền từ" / "Gõ chữ vào ô" / "Điền chữ"; "Điền từ" lại là sheet của `CONNECTIVE_CLOZE`.
- Import nhận dạng câu bằng **tên sheet** (nhãn hiển thị). Đổi nhãn là làm hỏng file cũ; vì vậy sheet "Trắc nghiệm" vẫn ra `CONNECTIVE_MCQ` sau D-192.
- `CONNECTIVE_MCQ` đã dùng làm trắc nghiệm chung ở 11 file seed demo (bản đồ, lịch trình, kiểm tra đầu vào, IELTS path, travel, final exams, reading practice).
- Thống kê theo dạng (D-62) chỉ nhóm 11 dạng; 31 dạng không thuộc nhóm nào nên không hiện.
- Thông báo lỗi lộ mã enum ("Dạng GRAMMAR_BUILD ..."), không có phiên bản file mẫu, 26 dạng chưa có file mẫu import.

## 2. Cách làm triệt để

1. **Một nguồn tên duy nhất ở backend.** Mỗi giá trị `QuestionType` mang: nhãn chuẩn tiếng Việt, tên IELTS gốc (nếu có), nhóm thống kê, có tự chấm, có file mẫu, có dán nhanh. Backend sinh tệp JSON danh mục dạng câu cho web; test backend báo lỗi khi tệp lệch enum, nên CI chặn mọi sai khác. Web (học viên, CMS, import, thống kê) đọc tệp này, bỏ 3 bảng nhãn đang viết tay; nhãn có ngay khi tải trang, không phải chờ API. Thông báo lỗi dùng nhãn, không dùng mã.
2. **Import nhận dạng bằng mã ổn định, không bằng nhãn.** File mẫu mới ghi mã dạng và phiên bản trong ô ẩn ở mỗi sheet (`type=MCQ; v=2`); tên sheet chỉ để người đọc. Đổi nhãn sau này không làm hỏng file.
3. **File cũ (không có mã) đi qua bảng tên cũ khai báo rõ.** Sheet "Trắc nghiệm" cũ → `MCQ` (đúng với cách dùng thực tế); "Điền từ" cũ → `CONNECTIVE_CLOZE`; "Điền chữ" cũ → `FILL_TEXT`… Màn xem trước khi nhập báo "file mẫu cũ, đã hiểu sheet X là dạng Y" để người nhập kiểm tra trước khi xác nhận.
4. **Sửa dữ liệu dùng sai dạng.** Seed demo: câu không phải từ nối đổi `CONNECTIVE_MCQ` → `MCQ` ở từng file nguồn; DB đã nạp dùng cùng cách D-192 (chỉ câu chưa có bài làm).
5. **Mọi dạng thuộc một nhóm thống kê** (mục 4), cập nhật D-62.

## 3. Bảng tên chuẩn (đề xuất)

Nguyên tắc: một nhãn dùng chung cho học viên, CMS và sheet import; bắt đầu bằng hành động; nói rõ "từ nối" chỉ khi đúng là dạng từ nối (FR-EX-01); IELTS hiện nhãn tiếng Việt, CMS kèm tên gốc tiếng Anh.

| Mã | Nhãn chuẩn | Nhóm | Thay cho |
|---|---|---|---|
| CONNECTIVE_MCQ | Trắc nghiệm từ nối | Từ nối | "Trắc nghiệm" (sheet) |
| CONNECTIVE_MATCH | Ghép hai vế bằng từ nối | Từ nối | "Ghép hai vế" |
| CONNECTIVE_CLOZE | Điền từ nối vào đoạn văn | Từ nối | "Điền từ", "Điền từ vào chỗ trống" |
| CONNECTIVE_REWRITE | Viết lại câu với từ nối | Từ nối | "Viết lại (từ nối)" |
| VIDEO_CONNECTIVE | Video từ kết nối | Từ nối | "Xem video từ kết nối" (D-185) |
| GRAMMAR_IDENTIFY | Nhận diện cấu trúc | Ngữ pháp | — |
| GRAMMAR_SPOT_FIX | Tìm và sửa lỗi | Ngữ pháp | — |
| GRAMMAR_BUILD | Xếp khối thành câu | Ngữ pháp | "Xếp khối", "Xếp khối tạo câu" |
| GRAMMAR_REWRITE | Viết lại câu theo cấu trúc | Ngữ pháp | "Viết lại (cấu trúc)" |
| MCQ | Trắc nghiệm một đáp án | Trắc nghiệm và điền | "Trắc nghiệm", "Trắc nghiệm thường" |
| CHOICE_MULTI | Trắc nghiệm nhiều đáp án | Trắc nghiệm và điền | "Chọn nhiều đáp án" |
| TRUE_FALSE | Đúng / Sai | Trắc nghiệm và điền | "Đúng Sai", "Đúng hoặc sai", "Đúng / Sai / Không có thông tin" |
| FILL_TEXT | Gõ đáp án vào chỗ trống | Trắc nghiệm và điền | "Điền từ", "Điền chữ", "Gõ chữ vào ô" |
| WORD_BANK | Chọn từ trong hộp từ | Trắc nghiệm và điền | "Hộp từ", "Chọn từ trong hộp" |
| MATCH_OPTIONS | Chọn đáp án từ danh sách chung | Trắc nghiệm và điền | "Chọn mục…" |
| LETTER_ORDER | Sắp xếp chữ cái thành từ | Từ vựng | "Sắp xếp chữ cái" |
| DICTATION | Chép chính tả | Nghe | — |
| LISTEN_FORM | Nghe và điền phiếu | Nghe | "Nghe điền phiếu thông tin" |
| LISTEN_RECORD | Nghe rồi ghi âm câu trả lời | Nói | "Nghe và nộp bản ghi", "Nghe rồi nộp audio" |
| WRITING | Viết tự luận | Viết | "Viết" (sheet) |
| SPEAKING | Luyện nói | Nói | "Nói" |
| VIDEO_SHORT / CUE / DISCUSS / PICTURE | Video phản xạ · Câu ngắn / Cue card / Thảo luận / Tả tranh | Nói | — |
| IELTS_TFNG | True / False / Not Given | IELTS | giữ tên gốc (học viên IELTS quen) |
| IELTS_YNNG | Yes / No / Not Given | IELTS | giữ tên gốc |
| IELTS_MATCH_INFO … IELTS_SHORT (15 dạng) | Nhãn tiếng Việt hiện có ở màn học viên; CMS thêm tên gốc trong ngoặc, ví dụ "Nối tiêu đề với đoạn (Matching headings)" | IELTS | CMS chỉ có tiếng Anh |

## 4. Nhóm thống kê (thay "10 dạng" của D-62)

Từ nối · Ngữ pháp · Trắc nghiệm và điền · Từ vựng · Nghe · Viết · Nói · IELTS. Mọi dạng thuộc đúng một nhóm.

## 5. Ngoài phạm vi, cần quyết định riêng

- File mẫu import cho 26 dạng chưa có (IELTS, video, nghe, chép chính tả, sắp xếp chữ cái).
- `TRUE_FALSE` gồm cả bộ TF/TFNG/YNNG trong khi IELTS có dạng riêng (D-157): giữ hay tách.
- PRD/SRS ghi "39 dạng" (SRS:155, PRD:110), FR-EX-01 thiếu "viết lại với từ nối" có trong PRD:101: cần chủ dự án cho phép mới sửa.
- Tài liệu BA lỗi thời: `question-editor-spec.md` (mục 1, 5.3), `question-type-mapping.md`, `question-types-d154.md` (LISTEN_RECORD "đợt sau").
