# Đặc tả kỹ thuật: Luyện phản xạ nói (#28)

Nháp 2026-12-09. Nguồn: D-183, D-197, D-198, FR-AI-03, FR-AI-04. Figma đề xuất: section 882:60 (page Màn hình web). Lệch PRD/SRS thì PRD/SRS đúng.

## 1. Mô hình

- **Kiểu câu mới `SPEAKING_REFLEX`** (họ SPEAKING, nhãn "Phản xạ nói"). Payload: `prompt` (chữ câu hỏi, bắt buộc, ≤ 300 ký tự), `audioAssetId` (audio thu sẵn, tùy chọn; thiếu thì trình duyệt đọc `prompt` bằng giọng của thiết bị), `maxSeconds` (15–30, mặc định 30).
- **Bộ phản xạ** = bộ câu hỏi mà mọi câu là `SPEAKING_REFLEX`, 5–10 câu (chỉnh được). Kiểm khi xuất bản: không trộn với kiểu khác, đủ số câu. Bộ thuộc kỹ năng SPEAKING nên tự hiện ở Bài tập → Luyện tập (D-197 mục 6).
- **Câu trả lời từng câu** dùng `speaking_submissions` gắn `attempt_id` như Nói hiện có; thêm cột `reflex_ms` (int, null).
- **Chấm cả bộ**: một job mới khi nộp lượt, lưu kết quả "đúng ý" từng câu và tổng hợp vào lượt.

## 2. Luồng học viên

1. Mở bộ: màn giới thiệu (số câu, thời gian mỗi câu, "trừ 1 lượt khi nộp đủ bộ", số lượt còn). Kiểm micro. Có lượt đang dở thì làm tiếp từ câu chưa trả lời (D-197 mục 4).
2. Mỗi câu: phát audio (hoặc giọng thiết bị) → phát xong **tự bật ghi âm** (D-197 mục 2), đếm ngược `maxSeconds`.
   - Trình duyệt đo **thời gian phản xạ** = lúc phát hiện tiếng nói đầu tiên (mức âm vượt ngưỡng liên tục ~150 ms) trừ lúc phát xong.
   - **Nghe lại**: dừng và bỏ bản ghi đang dở, phát lại, đồng hồ và mốc phản xạ tính lại từ lần phát xong cuối (D-197 mục 1). Không giới hạn số lần.
   - **Trả lời xong** hoặc hết giờ: dừng, chuyển WAV, tải lên như Nói hiện có, gửi kèm `reflexMs`. Sang câu kế sau 3 giây (chỉnh được ở client) hoặc bấm "Câu tiếp".
   - **Bỏ qua**: không tạo bản ghi, sang câu kế (D-197 mục 3).
3. Mỗi bản ghi tạo job chấm engine **không trừ lượt** (D-198 mục 1): chỉ phát âm, trôi chảy, transcript; không gọi Cam.
4. Câu cuối xong: nộp lượt. Nếu không có câu nào được trả lời thì nộp mà không chấm Cam, không trừ lượt.
5. Có ít nhất một câu: trừ 1 lượt (`AiTask.REFLEX_SET`, trọng số mặc định 1 trong `ai_task_weights`) và tạo job chấm bộ. Job chờ mọi job engine của lượt xong (còn đang chấm thì thử lại sau), rồi gửi Cam một lần: danh sách (câu hỏi, transcript) → "đúng ý" từng câu theo 3 mức Đúng / Một phần / Chưa đúng kèm một câu nhận xét ngắn.
6. Màn "Cam đang chấm bài" → kết quả bộ: điểm phát âm, trôi chảy trung bình; số câu đúng ý; phản xạ trung bình và nhãn từng câu. Chi tiết câu: nghe lại bản ghi, transcript, phát âm, trôi chảy, đúng ý, nhãn phản xạ. Câu trả lời mẫu của Cam: chưa làm (D-197 mục 5).

## 3. Quy tắc chấm

- **Câu im lặng / bỏ qua không chấm** (D-197 mục 3): bản ghi không có từ nào (transcript rỗng) hoặc ngắn hơn 1 giây thì đánh dấu "Không chấm", không tính vào trung bình, không gửi Cam. Ngưỡng UNCLEAR của Nói thường (dưới 3 giây, dưới 5 từ) **không áp** cho kiểu này vì câu trả lời phản xạ thường ngắn.
- **Phản xạ**: nhanh < 2 giây, bình thường 2–4 giây, chậm > 4 giây; ngưỡng chỉnh được (cấu hình backend, trả kèm kết quả). Không vào điểm (Q-17).
- **Điểm lượt**: mỗi câu được chấm có điểm = trung bình (phát âm, trôi chảy, đúng ý quy về 0–1; Đúng = 1, Một phần = 0,5, Chưa đúng = 0). Câu không chấm được 0.
- **`reflexMs` từ trình duyệt**: máy chủ chỉ nhận 0 ≤ reflexMs ≤ maxSeconds × 1000; ngoài khoảng thì lưu null (D-198 mục 4).

## 4. Luồng lỗi

| Tình huống | Xử lý |
|---|---|
| Micro bị chặn | Màn hướng dẫn bật micro, không bắt đầu được |
| Hết lượt lúc vào bộ | Kiểm lượt khi bắt đầu lượt mới; hết lượt thì màn giới thiệu báo và không cho bắt đầu (lỗi hết lượt như hiện có) |
| Hết lượt lúc nộp (tiêu ở nơi khác giữa chừng) | Nộp được, kết quả chỉ có phát âm, trôi chảy; "đúng ý" ghi "Chưa chấm vì hết lượt"; không trừ |
| Mất mạng khi tải bản ghi | Giữ bản ghi trong bộ nhớ, nút "Gửi lại" (dùng lại cơ chế giữ permit của `useAudioAnswer`) |
| Thoát giữa chừng | Lượt giữ nguyên; vào lại làm tiếp từ câu chưa có bản ghi |
| Job engine một câu lỗi | Câu đó "Chưa chấm được", không ảnh hưởng câu khác, không tính lượt |
| Job chấm bộ lỗi hẳn | Hoàn lượt (cơ chế hoàn hiện có), kết quả không có "đúng ý" |

## 5. Phạm vi kỹ thuật

- Backend: enum + migration V67 (CHECK kiểu câu, cột `reflex_ms`, trọng số `REFLEX_SET`, kind job mới nếu `ai_jobs` có CHECK), validator, strategy chấm engine-only cho `SPEAKING_REFLEX` (không gọi Cam), handler job bộ, nối vào `SubmissionService` khi nộp lượt, kiểm xuất bản bộ, cấu hình ngưỡng.
- Web: form CMS kiểu mới (chữ câu hỏi, audio, giới hạn giây), phiên làm bộ riêng trong `Player` (như `ReflexSession`), phát hiện tiếng nói bằng `AnalyserNode`, giọng thiết bị bằng `speechSynthesis`, màn kết quả.
- Seed demo: một bộ phản xạ 6 câu (chỉ chữ, dùng giọng thiết bị) ở kỹ năng Nói, file seed được commit.
- Ngoài phạm vi: câu trả lời mẫu của Cam, audio câu trả lời mẫu, mobile.

## 6. Còn mở (theo mặc định trong bản vẽ, đổi được sau)

Tự sang câu sau 3 giây; làm lại bộ = lượt mới, trừ lượt khi nộp; kiểm tra micro tùy chọn.
