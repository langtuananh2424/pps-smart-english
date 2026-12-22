# Đặc tả: Clip phản xạ ba bước (D-248)

Nháp 2026-12-21, chốt 2026-12-22 (D-248). Nguồn: đề xuất của Ban Giám đốc qua chủ dự án (bám video mẫu YouTube `le0ZQNqhCdE` chủ dự án gửi), chủ dự án chốt "tách thành luồng và dạng câu hỏi mới, vẫn giữ dạng phản xạ cũ". Liên quan: FR-AI-03, FR-AI-04, FR-EX-04, D-147, D-156, D-158, D-177, D-183, D-197, D-198, D-202. Câu trả lời của chủ dự án: mục 9 (BQ-26, đã trả lời). Cách pps-education làm Video phản xạ: mục 10. Lệch PRD/SRS thì PRD/SRS đúng.

Ghi chú: phiên soạn đặc tả không mở được video mẫu (mạng chặn YouTube). Theo chủ dự án, video mẫu đã chừa sẵn khoảng lặng để trả lời sau mỗi câu hỏi nhưng khoảng lặng không chính xác, nên mốc dừng do người soạn đặt và chỉnh (mục 2).

## 1. Khác gì hai dạng phản xạ đang có

| | Video phản xạ (`SPEAKING` + `VIDEO_*`, D-158, D-177) | Phản xạ nói (`SPEAKING_REFLEX`, D-183, D-197, D-198) | **Clip phản xạ (mới)** |
|---|---|---|---|
| Nguồn câu hỏi | Video của nhóm, dừng ở mốc `at` | Audio hoặc giọng thiết bị | Video của nhóm, dừng ở mốc `at` |
| Thứ tự | Từng câu: xem → (viết) → nói → câu sau | Từng câu: nghe → nói | **Cả clip qua từng bước**: viết hết các câu → tập nói hết → nói thật theo clip |
| Chấm | Cam chấm từng bản ghi (GV, DM, P), trừ lượt từng câu | Engine từng câu, Cam "đúng ý" cả bộ một lần | Bước 1: Cam chấm cả vòng; bước 2: không chấm; bước 3: engine từng câu + Cam cả clip một lần |

Hai dạng cũ giữ nguyên, không đổi dữ liệu, API hay màn làm bài.

## 2. Mô hình dữ liệu

- **Kiểu câu mới `REFLEX_CLIP`** (họ SPEAKING, nhãn đề xuất "Clip phản xạ"). Kiểu riêng chứ không là biến thể `SPEAKING` vì luồng làm bài và cách chấm khác (nguyên tắc 4 của `question-type-standard.md`), giống lý do tách `SPEAKING_REFLEX`.
- **Một clip = một nhóm câu** (`question_groups`) có video (tải lên hoặc YouTube, D-156). Đợt đầu một bộ là một clip: mọi câu của bộ là `REFLEX_CLIP`, cùng một nhóm, 1–20 câu (chỉnh được), sắp theo `at` tăng dần; mốc không trùng nhau (kiểm khi lưu câu và khi xuất bản).
- **`payload` mỗi câu:**
  - `prompt`: chữ câu hỏi như trong video, bắt buộc, ≤ 300 ký tự. Bước 1 hỏi bằng chữ này.
  - `at`: giây video dừng để học viên trả lời, bắt buộc, tăng dần, nhỏ hơn thời lượng video nếu biết. Mốc đặt **ngay trước câu hỏi kế tiếp** (sau khoảng lặng có sẵn trong video), vì khoảng lặng của video không chính xác. Người soạn (Phòng Đào tạo, giáo viên theo D-231) chỉnh mốc trong CMS (mục 8).
  - `sampleAnswer`: câu trả lời mẫu, tùy chọn, ≤ 500 ký tự. Có thì Cam dùng làm tham chiếu khi chấm và gợi ý sửa; không có thì chấm theo câu hỏi.
  - `hint`: gợi ý ý trả lời cho học viên ở bước 1, tùy chọn, ≤ 300 ký tự.
  - `maxSeconds`: giới hạn nói ở bước 3, 10–60, mặc định 30.
- **Cài đặt**: đợt đầu ở cấu hình `app.reflex-clip.*` (chưa chỉnh theo từng nhóm): số vòng viết tối đa (mặc định 3), ngưỡng đạt của clip ở bước 3 (mặc định 70%), giới hạn nói, ngưỡng tập nói.
- **Bước hiện tại** (`WRITE`, `REHEARSE`, `PERFORM`) máy chủ suy ra từ câu trả lời viết và câu đã tập nói, không lưu riêng; máy chủ quyết bước nào đã mở, như `ReflexProgress` của Video phản xạ.
- **Câu trả lời viết**: bảng mới `reflex_clip_answers` (lượt, câu, vòng, chữ, kết quả chấm của câu ở vòng đó). Không dùng `writing_sessions` vì mỗi vòng chấm nhiều câu một lần, không phải một bài viết.
- **Bản ghi bước 3**: `speaking_submissions` gắn `attempt_id` như Nói hiện có, thêm `reflex_ms` (đã có từ D-198).
- **Bản tập nói bước 2**: không tải lên máy chủ (mục 4.2); máy chủ chỉ nhận "đã tập xong câu X" (bảng `reflex_clip_rehearsals`).

## 3. Luồng học viên

Một lượt đi qua ba bước theo thứ tự. Thoát giữa chừng thì vào lại làm tiếp đúng bước và đúng câu (giữ nguyên lượt). Màn mở đầu cho biết ba bước, số câu, số lượt chấm sẽ dùng và số lượt còn.

### 3.1 Bước 1 · Viết (dạng chat)

1. Màn chat với Cam. Cam hỏi lần lượt từng câu bằng chữ `prompt` (kèm nút "Nghe câu hỏi" phát đúng đoạn video của câu đó, từ mốc câu trước đến `at`, và `hint` nếu có).
2. Học viên gõ trả lời (≤ 500 ký tự, tiếng Anh), gửi, Cam hỏi câu kế. Chưa chấm từng câu.
3. Trả lời xong câu cuối: nộp cả vòng, màn "Cam đang chấm bài". Cam chấm cả vòng **một lần** (mục 5.1).
4. Cam gửi tổng hợp trong chat: mỗi câu Đạt / Chưa đạt kèm một câu nhận xét ngắn.
5. Còn câu chưa đạt và còn vòng: Cam hỏi lại **chỉ các câu chưa đạt** (vòng 2, 3…), học viên viết lại, chấm lại các câu đó một lần.
6. Hết câu chưa đạt, hoặc hết vòng: câu vẫn chưa đạt thì hiện bản sửa của Cam (như D-177 mục 1) để học viên tham khảo. Mở bước 2.

### 3.2 Bước 2 · Tập nói theo kịch bản

1. Mỗi câu hiện câu hỏi và **kịch bản** = câu trả lời viết đạt của học viên (câu chưa đạt thì bản sửa của Cam).
2. Học viên bấm ghi, đọc to kịch bản. Máy kiểm học viên có thật sự nói (mục 4.2). Đạt thì đánh dấu câu xong; chưa đạt thì báo "Mình chưa nghe rõ bạn đọc, thử lại nhé" và đọc lại, không giới hạn số lần.
3. Không chấm điểm, không gọi Cam, không trừ lượt. Xong mọi câu thì mở bước 3.

### 3.3 Bước 3 · Nói theo clip

1. Toàn màn hình, xin micro (như D-158 mục 2). Video phát từ đầu, không tua, không đổi tốc độ.
2. Video phát câu hỏi và khoảng lặng có sẵn, đến mốc `at` (ngay trước câu hỏi kế) thì dừng. Không hiện kịch bản.
3. **Học viên tự bấm "Bắt đầu ghi âm"** (không tự bật như `SPEAKING_REFLEX`; pps-education cũng tách nút ghi riêng để tiếng video không lẫn vào bài nói). Chỉ ghi được khi video đang dừng ở mốc. Đếm ngược `maxSeconds` từ lúc bấm.
4. Thời gian phản xạ (chỉ là thông tin, Q-17) = từ lúc video dừng ở mốc đến lúc phát hiện tiếng nói đầu tiên trong bản ghi, đo trên trình duyệt như `SPEAKING_REFLEX`; máy chủ chỉ nhận giá trị trong khoảng hợp lệ (D-198 mục 4).
5. Học viên bấm "Xong" hoặc hết giờ: tải bản ghi lên, tạo job chấm engine chạy nền (mục 5.3), video phát tiếp đến mốc sau ngay, không chờ kết quả.
6. Không có nghe lại, không bỏ qua câu (bước 3 là phần "thi thật" của clip). Mất mạng khi tải: giữ bản ghi trong bộ nhớ, video vẫn đi tiếp, gửi lại khi có mạng (dùng lại cơ chế của `useAudioAnswer`).
7. Hết video: nộp bước 3, màn "Cam đang chấm bài", rồi màn kết quả (mục 6).

## 4. Kiểm tra từng bước

### 4.1 Đạt ở bước 1

Mỗi câu Cam trả về một trong ba mức như D-198: Đúng ý / Một phần / Chưa đúng, và lỗi ngữ pháp, từ vựng nặng có hay không. **Đạt** khi Đúng ý và không có lỗi nặng. Lý do: bước 1 để học viên chuẩn bị bài nói đúng ý và đúng câu, chưa cần chấm band.

### 4.2 "Có nói thật" ở bước 2

Kiểm trên trình duyệt, không tải lên: thời gian có tiếng (mức âm vượt ngưỡng, như đo phản xạ của `SPEAKING_REFLEX`) ≥ 50% thời gian đọc ước tính của kịch bản (số từ × 0,4 giây), và tối thiểu 1 giây. Ngưỡng chỉnh được ở cấu hình. Cách này chỉ chặn được "không nói gì", không chặn được nói sai chữ; muốn chặn đọc sai kịch bản thì cần chép lời (câu hỏi 9.3).

### 4.3 Chấm bước 3

Như mục 5.3. Kết quả clip: Đạt khi điểm clip ≥ ngưỡng của nhóm (mặc định 70%, như D-177 mục 2).

## 5. Chấm và trừ lượt

Mọi lần gọi Cam đi qua hàng đợi `ai_jobs` hiện có (thử lại, hoàn lượt khi lỗi, ghi token). Bước 1 là chữ nên job chạy nhanh, học viên chờ vài giây ở màn "Cam đang chấm bài"; không cần cơ chế riêng.

### 5.1 Bước 1

- Job mới `REFLEX_CLIP_WRITE_GRADE`, một job mỗi vòng, gửi Cam danh sách (câu hỏi, câu trả lời mẫu nếu có, câu trả lời của học viên). Trả về mỗi câu: mức đúng ý, có lỗi nặng hay không, nhận xét ngắn, bản sửa (chỉ khi là vòng cuối và câu chưa đạt).
- Trừ lượt: tác vụ mới `AiTask.REFLEX_CLIP_WRITE`, mặc định 1 lượt mỗi vòng (trọng số chỉnh ở `ai_task_weights`). Hết lượt thì không nộp được vòng; báo hết lượt như hiện có.

### 5.2 Bước 2

Không chấm, không trừ lượt.

### 5.3 Bước 3

- Mỗi bản ghi: job engine (phát âm, trôi chảy, chép lời) chạy nền, **không trừ lượt**, giống `ReflexSetSpeakingStrategy` (D-198 mục 1).
- Hết clip: job mới `REFLEX_CLIP_SPEAK_GRADE`, chờ mọi job engine của lượt xong (cách hoãn của `ReflexSetGradeHandler`), rồi gửi Cam **một lần** danh sách (câu hỏi, câu trả lời mẫu, câu trả lời đã viết ở bước 1, bản chép lời bước 3). Cam chấm mỗi câu: đúng ý (3 mức) và GV, DM theo rubric Video phản xạ (D-177 mục 3). P lấy từ engine. Điểm câu = trung bình GV, DM, P; điểm clip = trung bình các câu.
- Trừ lượt: tác vụ mới `AiTask.REFLEX_CLIP_SPEAK`, mặc định 1 lượt cả clip, trừ lúc nộp bước 3. Hết lượt lúc nộp: kết quả chỉ có phát âm, trôi chảy, ghi "Chưa chấm nội dung vì hết lượt" (như D-198).
- Bản ghi im lặng hoặc dưới 1 giây: câu "Không chấm", tính 0 trong điểm clip (khác `SPEAKING_REFLEX`, vì ở bước 3 học viên không được bỏ qua).
- Bài giáo viên giao không trừ lượt (D-130).

### 5.4 Hiện kết quả trong lúc làm

D-147 ẩn điểm Viết/Nói khi lượt chưa xong. Bước 1 cần hiện Đạt/Chưa đạt, nhận xét và bản sửa ngay trong lượt, nên đây là ngoại lệ có chủ đích như D-177 (không hiện điểm số). Bước 3 giữ D-147: kết quả chỉ hiện sau khi nộp và chấm xong.

## 6. Màn kết quả

Điểm clip và Đạt/Chưa đạt; trung bình phát âm, trôi chảy, phản xạ. Mỗi câu: câu hỏi, câu đã viết, nghe lại bản ghi, bản chép lời, đúng ý, GV, DM, P, nhãn phản xạ (nhanh/bình thường/chậm theo ngưỡng của `SPEAKING_REFLEX`, chỉ là thông tin, Q-17). XP theo lượt như hiện có.

## 7. Luồng lỗi

| Tình huống | Xử lý |
|---|---|
| Micro bị chặn | Bước 2 và 3 không bắt đầu được, hiện hướng dẫn bật micro; bước 1 vẫn làm được |
| Hết lượt khi nộp vòng viết | Không nộp được, giữ chữ đã gõ (lưu ở máy), báo hết lượt |
| Job chấm vòng viết lỗi hẳn | Hoàn lượt, cho nộp lại vòng đó |
| Job engine một bản ghi lỗi | Câu đó "Chưa chấm được", tính 0, không ảnh hưởng câu khác |
| Job chấm clip lỗi hẳn | Hoàn lượt; kết quả chỉ có phát âm, trôi chảy |
| Video YouTube không tải được hoặc bị chặn | Báo lỗi, không vào được bước 3; bước 1, 2 vẫn làm được vì đã có chữ câu hỏi |
| Thoát giữa bước 3 | Câu đã nói giữ nguyên; vào lại thì video phát từ mốc câu trước của câu chưa nói |

## 8. CMS và phạm vi

- **CMS**: form nhóm "Clip phản xạ": video, rồi danh sách câu. Xem video ngay trong form, nút "Đặt mốc tại đây" lấy giây hiện tại vào `at`; sửa mốc bằng ô số giây (bước 0,1 giây) và nút xem thử "phát 3 giây trước mốc rồi dừng" để người soạn kiểm mốc đã ngay trước câu kế chưa. Kiểm khi xuất bản: mọi câu cùng kiểu, `at` tăng dần, đủ số câu.
- **Nơi dùng**: bài tập gắn bài giảng, đề luyện tập kỹ năng Nói, bài giáo viên giao. Không dùng ở bộ chế độ thi và đề đầu vào.
- **Bài giao**: tính xong khi có lượt Đạt (như D-177 mục 5).
- **Ngoài phạm vi đợt đầu**: nhập hàng loạt (Excel/JSON), mobile, giám sát (Q-23), giáo viên tự chấm thay Cam.
- **Dùng lại**: phát video và dừng ở mốc (`ReflexVideo`, `LockedYouTube`), ghi âm và tải lên (`useAudioAnswer`), đo phản xạ (`speakingReflex`), engine và hoãn job (`ReflexSetSpeakingStrategy`, `ReflexSetGradeHandler`), rubric GV/DM/P (`ReflexScoring`), khung chat (Cam).

## 9. Đã chốt (BQ-26 → D-248, 2026-12-22)

Chủ dự án: câu 1 như dưới, "còn lại thì theo đề xuất".

1. **Bước 3 dừng ở mốc, học viên tự bấm ghi âm.** Video đã có khoảng lặng để trả lời nhưng không chính xác, nên video dừng ngay trước câu hỏi kế; người soạn, giáo viên chỉnh được mốc dừng (mục 2, 3.3, 8).
2. Đạt ở bước viết: Cam đánh giá Đúng ý và không có lỗi ngữ pháp, từ vựng nặng; tối đa 3 vòng, hết vòng hiện bản sửa rồi sang bước 2.
3. Bước tập nói chỉ đo trên máy (có tiếng ≥ 50% thời gian đọc ước tính), không tải lên, không tốn lượt.
4. Trừ lượt: bước viết 1 lượt mỗi vòng, bước 3 1 lượt cả clip; trọng số chỉnh được.
5. Bước 3 không nghe lại, không bỏ qua; câu im lặng tính 0.
6. Làm lại clip: lượt mới đi lại ba bước, bước viết điền sẵn câu trả lời của lượt trước.
7. `sampleAnswer` tùy chọn.
8. Mã `REFLEX_CLIP`, nhãn "Clip phản xạ".
9. Code theo màn Video phản xạ và khung chat Cam hiện có, vẽ Figma sau.
10. Cho phép ghi kiểu mới vào PRD (FR-EX-04) và SRS (FR-AI-03, FR-AI-04).

## 10. Tham khảo pps-education (Video phản xạ, UC-23b, bản 2026-10)

Nguồn: `pps-education` `docs/uc/phan-he-07-lms-portal.md` (UC-23b, bổ sung V139 và 2026-10-07), `ReflexVideoTaskPage.tsx`, `ReviewVideoQuestion`.

| Điểm | pps-education | Clip phản xạ |
|---|---|---|
| Dữ liệu câu | `timestampSeconds` (mốc dừng), `prompt`, `maxRecordingSeconds`, `maxAttempts`, dạng câu (SHORT, PART2, PET4, PICTURE) | `at`, `prompt`, `maxSeconds`, thêm `sampleAnswer`, `hint`; một dạng |
| Thứ tự | **Từng câu**: video dừng ở mốc → viết → nói → câu sau (giống Video phản xạ hiện có của dự án này) | **Cả clip theo bước**: viết hết → tập nói hết → nói theo clip |
| Bước viết | AI chấm ngữ pháp từng câu ngay, đạt 70% mới mở ghi âm, tối đa 3 lần | Cam chấm cả vòng một lần, hỏi lại câu chưa đạt, tối đa 3 vòng |
| Bước nói | AI chấm nội dung từng bản ghi ngay, đạt 70% mới sang câu sau, tối đa 3 lần | Không chặn giữa chừng: engine chấm nền, Cam chấm cả clip cuối bài |
| Ghi âm | Học viên tự bấm "Bắt đầu ghi âm"; "Ghi âm lại" phát lại video từ mốc rồi chờ bấm ghi (để tiếng video không lẫn vào bài nói) | Giữ cách tự bấm ghi; không ghi lại, không nghe lại ở bước 3 |
| Video | YouTube khóa (`controls=0`, lớp phủ chặn tua), học viên được tự dừng/phát; xem lại tự do khi đã xong | Dùng `ReflexVideo`, `LockedYouTube` hiện có (đã khóa tua) |
| Ngưỡng | 70% cố định trong code | Cấu hình, người soạn chỉnh theo nhóm |
| Không có | Tập nói theo kịch bản | Có (bước 2) |

Bài học lấy về: tách nút ghi âm khỏi lúc video dừng; mốc dừng do người soạn đặt từng câu; ngưỡng và số lần cần chỉnh được thay vì cố định trong code.
