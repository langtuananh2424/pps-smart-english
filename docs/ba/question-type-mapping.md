# Bảng ánh xạ 39 dạng Figma → kiểu câu hỏi

Bản nháp ngày 2026-11-29, chờ chủ dự án duyệt. Bảng này thay cho "bảng ánh xạ" mà D-26 nhắc tới; theo D-154, mỗi dạng có kiểu riêng khi cần.
Số 10.xx trong tài liệu ứng với khung Figma cũ 12.xx (trang "Archive · Bản cũ") và mục 13 "Luyện tập PPS · Danh mục dạng bài" ở trang Design.
"ĐỀ XUẤT" là ánh xạ suy từ code hiện có, tài liệu chưa nói.

Chú thích cột Chấm: **Tự chấm** là bộ chấm của backend; **Cam chấm** là chấm bằng mô hình, trừ lượt.

| Mã | Dạng (Figma) | Kiểu câu / loại | Chấm | Trạng thái |
|---|---|---|---|---|
| 10.01 | Chọn một đáp án | CONNECTIVE_MCQ | Tự chấm | Có |
| 10.02 | Chọn từ trong câu | ĐỀ XUẤT: CONNECTIVE_MCQ (lựa chọn là từ trong câu) | Tự chấm | Cần chốt (có thể là GRAMMAR_IDENTIFY) |
| 10.03 | Chọn nhiều đáp án | CHOICE_MULTI | Tự chấm | Có |
| 10.04 | Đúng hoặc sai | TRUE_FALSE | Tự chấm | Có |
| 10.05 | Điền từ | FILL_TEXT | Tự chấm | Có |
| 10.06 | Điền từ theo nhóm | ĐỀ XUẤT: FILL_TEXT trong nhóm câu | Tự chấm | Cần chốt "theo nhóm" là gì |
| 10.07 | Điền từ theo hình | ĐỀ XUẤT: FILL_TEXT + ảnh của câu | Tự chấm | Có (ảnh câu) |
| 10.08 | Chọn từ trong hộp | WORD_BANK | Tự chấm | Có |
| 10.09 | Điền vào đoạn văn | ĐỀ XUẤT: CONNECTIVE_CLOZE | Tự chấm | Cần chốt (khác 10.05, 10.16) |
| 10.10 | Sắp xếp câu | GRAMMAR_BUILD | Tự chấm | Có; UC chưa xác nhận |
| 10.11 | Sắp xếp chữ cái | LETTER_ORDER | Tự chấm | Có |
| 10.12 | Đề ảnh · Trắc nghiệm | ĐỀ XUẤT: CONNECTIVE_MCQ + ảnh câu | Tự chấm | Cần chốt nếu lựa chọn là ảnh |
| 10.13 | Đề ảnh · Điền từ | ĐỀ XUẤT: FILL_TEXT + ảnh câu | Tự chấm | Trùng ý với 10.07 |
| 10.14 | Đọc hiểu · Lưới A–D | ĐỀ XUẤT: CONNECTIVE_MCQ trong nhóm có đoạn đọc | Tự chấm | Cần chốt "lưới" |
| 10.15 | Đọc hiểu · Đáp án chung A–J | MATCH_OPTIONS | Tự chấm | Có; Figma A–J, D-144 ghi A..H |
| 10.16 | Đọc điền từ | ĐỀ XUẤT: CONNECTIVE_CLOZE trong nhóm đoạn đọc | Tự chấm | Cần chốt |
| 10.17 | Đọc · Nhóm câu độc lập | Bố cục nhóm có đoạn đọc, câu là kiểu tự chấm bất kỳ | Theo từng câu | Có (nhóm câu) |
| 10.18 | Nghe · Chọn đáp án chữ | ĐỀ XUẤT: CONNECTIVE_MCQ trong nhóm có audio | Tự chấm | Nhóm nghe chưa bắt buộc audio |
| 10.19 | Nghe · Chọn hình | ĐỀ XUẤT: CONNECTIVE_MCQ, lựa chọn là ảnh | Tự chấm | Thiếu: lựa chọn chưa có ảnh |
| 10.20 | Nghe · Chọn nhiều đáp án | ĐỀ XUẤT: CHOICE_MULTI trong nhóm có audio | Tự chấm | Như 10.18 |
| 10.21 | Nghe · Điền từ | ĐỀ XUẤT: FILL_TEXT trong nhóm có audio | Tự chấm | Như 10.18 |
| 10.22 | Nghe · Điền phiếu thông tin | LISTEN_FORM | Tự chấm | Có |
| 10.23 | Nghe · Nộp audio | LISTEN_RECORD | Cam chấm | Có |
| 10.24 | Nghe · Nhóm câu | Bố cục nhóm có audio | Theo từng câu | Cần chốt khác 10.33 thế nào |
| 10.25 | Nghe ép | Cờ bộ: playbackMode LOCKED (FR-EX-10) | Theo từng câu | Có |
| 10.26 | Viết tự luận | WRITING | Cam chấm; giáo viên sửa điểm khi là bài giao (D-168) | Có |
| 10.27 | Nói · Tải bản ghi | ĐỀ XUẤT: SPEAKING | Cam chấm | Cần chốt khác 10.35 thế nào |
| 10.28 | Video phản xạ · Câu ngắn | VIDEO_SHORT | Viết rồi Nói, Cam chấm (D-177) | Có, đang bổ sung D-177 |
| 10.29 | Video phản xạ · Cue card | VIDEO_CUE | Cam chấm (D-177) | Như 10.28 |
| 10.30 | Video phản xạ · Thảo luận | VIDEO_DISCUSS | Cam chấm (D-177) | Như 10.28 |
| 10.31 | Video phản xạ · Tả tranh | VIDEO_PICTURE | Cam chấm (D-177) | Như 10.28 |
| 10.32 | Video từ kết nối | VIDEO_CONNECTIVE | Tự chấm | Có |
| 10.33 | Luyện nghe | ĐỀ XUẤT: nhóm có audio + kiểu tự chấm | Tự chấm | Cần chốt |
| 10.34 | Chép chính tả | DICTATION | Tự chấm | Có |
| 10.35 | Luyện nói | SPEAKING | Cam chấm | Có |
| 10.36 | Ghép hai vế | CONNECTIVE_MATCH | Tự chấm | Có |
| 10.37 | Viết lại với từ nối | CONNECTIVE_REWRITE | Luật rồi Cam chấm | Enum, validator có; màn làm bài và form CMS riêng làm sau (D-178) |
| 10.38 | Tìm và sửa lỗi | GRAMMAR_SPOT_FIX | Tự chấm | Có |
| 10.39 | Lô bài tập | Không phải kiểu câu: bộ gộp nhiều dạng | Theo từng câu | Cần chốt: bộ bài hay nhập hàng loạt |

## Kiểu không thuộc 39 dạng

| Kiểu | Nhóm | Ghi chú |
|---|---|---|
| GRAMMAR_IDENTIFY | Ngữ pháp (FR-EX-02) | Chưa có dạng Figma; có thể là 10.02 |
| GRAMMAR_REWRITE | Ngữ pháp (FR-EX-02) | Sau D-178 không còn gắn 10.37 |
| IELTS_* (17 kiểu) | IELTS Reading/Listening (D-157) | Thuộc mục IELTS |

## Điểm cần chủ dự án chốt
1. 10.02 "Chọn từ trong câu": CONNECTIVE_MCQ hay GRAMMAR_IDENTIFY.
2. 10.05, 10.09, 10.16: FILL_TEXT hay CONNECTIVE_CLOZE; 10.06 "theo nhóm" là gì.
3. 10.12, 10.19: lựa chọn là ảnh (cần thêm chỗ lưu ảnh cho lựa chọn).
4. 10.14 "Lưới A–D"; 10.15 tối đa A–J hay A–H.
5. Nhóm nghe 10.18, 10.20, 10.21, 10.24, 10.33 có khác nhau không; nhóm nghe có bắt buộc audio không.
6. 10.27 và 10.35 có khác bố cục không.
7. 10.39 "Lô bài tập" là bộ bài hay chức năng nhập hàng loạt.

## Tài liệu lỗi thời cần sửa theo bảng này
- `use-cases.md`: 10.37 ghi GRAMMAR_REWRITE; 10.25 ghi "Tự động"; nhánh thử lại chỉ ở 10.01 (D-150 áp mọi dạng tự chấm).
- `question-types-d154.md`: LISTEN_RECORD ghi "đợt sau" (đã có).
- `question-editor-spec.md`: danh sách kiểu backend đã cũ.
- `question-data-design.md`: "một số ít kiểu chấm" (đã thay bằng D-154).
