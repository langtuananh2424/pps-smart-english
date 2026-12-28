# Đặc tả nhập hàng loạt câu hỏi theo gói chuẩn (D-195)

Phiên bản 2026-12-11: chủ dự án đã trả lời mục 13 (D-204); dạng câu theo chuẩn D-202 (12 kiểu, biến thể và thẻ: `question-type-standard.md`). Nguồn: D-195, D-182 mục 6, D-196, FR-ADM-02, FR-ADM-06, `question-editor-spec.md` mục 5. Chỗ lệch PRD/SRS thì PRD/SRS đúng.

## 1. Mục tiêu và phạm vi

- Nhập được **cả bộ câu hỏi** cho mọi dạng (12 kiểu chuẩn D-202 cùng biến thể), gồm Phần (D-182), nhóm câu, media, kể cả khung IELTS.
- Một **định dạng gói chuẩn** ở backend. Excel, Dán nhanh, JSON chỉ là bộ chuyển đổi sang gói; Word làm sau.
- **Nhập lại để cập nhật** đúng câu nhờ khóa ổn định; câu đã có lượt làm thì báo lỗi dòng đó.
- **Xuất ngược** bộ ra Excel cùng định dạng.
- Dùng chung bộ luật kiểm tra với CMS soạn tay: câu nào soạn tay không lưu được thì nhập cũng không qua.

Ngoài phạm vi: nhập từ Word (giai đoạn 3), nhập bộ luyện thêm (giữ như hiện tại: không cho nhập). Đề kiểm tra đầu vào nhập được từ D-252.

## 2. Hiện trạng giữ lại

Đã có trong `exercise/bulk` và `Web/src/features/admin/cms/import`: dán nhanh 5 dạng, Excel (Apache POI, đọc SAX, chặn XXE và zip bomb) cho 16 dạng, xem trước, chế độ `ALL_OR_NOTHING` / `SKIP_INVALID`, lô nhập `import_batches`, lịch sử 50 lô, hoàn tác lô, cảnh báo trùng theo `prompt_hash`, file mẫu, audit `IMPORT` / `UNDO_IMPORT`. Các phần này giữ nguyên và chuyển sang đi qua gói chuẩn.

Chưa có: nhóm câu và Phần khi nhập (`BaseTemplate` luôn đặt `groupId = null`), 26 dạng (17 IELTS, LETTER_ORDER, DICTATION, LISTEN_FORM, LISTEN_RECORD, VIDEO_*), media, khóa ổn định, cập nhật câu, JSON, xuất, chạy nền, chế độ Thay thế, sửa tại chỗ.

## 3. Gói chuẩn

Một gói là cây Bộ → Phần → Nhóm → Câu → Lựa chọn. Dạng JSON (cũng là đầu vào của nguồn JSON):

```json
{
  "format": "pps-bank/1",
  "parts": [
    { "key": "P1", "title": "Part 1", "passageHtml": "<p>...</p>",
      "audio": "M42", "playLimit": 1, "sortOrder": 1 }
  ],
  "groups": [
    { "key": "G1", "part": "P1", "layout": "IELTS_TABLE", "promptHtml": "<p>...</p>",
      "audio": null, "video": null, "sortOrder": 1 }
  ],
  "questions": [
    { "key": "Q001", "group": "G1", "type": "MCQ", "sortOrder": 1,
      "prompt": "Which picture ...", "promptHtml": null,
      "choices": [
        { "label": "A", "contentHtml": "", "image": { "media": "M57", "alt": "Xe buýt", "size": "MD", "pos": "center" }, "isCorrect": true }
      ],
      "payload": null, "explanation": "...", "tags": ["RELATIVE_CLAUSE"],
      "media": [ { "media": "M58", "role": "DIAGRAM", "size": "MD", "alt": "Sơ đồ" } ] }
  ]
}
```

- `payload` theo đúng cấu trúc của từng dạng như CMS đang lưu (MATCH: `left/right/pairs`, CLOZE: `text/blanks`...). Gói không có cấu trúc riêng nào khác CMS.
- Tham chiếu giữa các tầng bằng `key` (chuỗi, tối đa 64 ký tự, `[A-Za-z0-9._-]`), duy nhất trong bộ theo từng loại (Phần, Nhóm, Câu).
- Media chỉ ghi **mã media** (mục 5), không mang file.
- Ảnh trong lựa chọn theo D-196: `image` với `alt` bắt buộc; backend ghép thành `<img data-asset-id ... alt data-size data-pos>` trong `content_html`.

## 4. Khóa ổn định và nhập lại

- Thêm cột `external_key` (nullable) cho `questions`, `question_groups` (Phần là nhóm cấp trên nên dùng chung), unique `(bank_id, external_key)`. Migration SQL PostgreSQL mới, tương thích ngược (cột nullable, không đổi dữ liệu cũ).
- Câu cũ chưa có khóa: khi xuất, hệ thống gán `Q{id}` và lưu lại, để lần nhập sau khớp đúng.
- Quy tắc khớp từng câu trong gói:

| Trường hợp | Xử lý |
|---|---|
| `key` chưa có trong bộ | Tạo câu mới |
| `key` đã có, câu **chưa** có lượt làm | Cập nhật câu (nội dung, lựa chọn, payload, media, thứ tự) |
| `key` đã có, câu **đã** có lượt làm | Lỗi dòng: "Câu đã có học viên làm, sửa trong CMS" (chủ dự án chọn 2026-12-08) |
| Câu trong bộ không có trong gói | Giữ nguyên |
| Đổi dạng câu qua nhập | Coi như câu đã có lượt làm nếu có bài nộp; chưa có thì cho đổi |

- "Đã có lượt làm" dùng **một** truy vấn chung với CMS, phải gồm mọi bảng có FK tới `questions`: `student_answers`, `writing_sessions`, `speaking_submissions`, `assignments`, `regrade_runs`, `attempt_question_checks`, `attempt_questions`, `script_views` (mục 11, lỗi a).
- Nhóm và Phần khớp theo cùng cách; nhóm đã có câu có lượt làm thì không đổi được bài đọc, audio, bố cục.
- Chế độ **Thay thế** (xóa câu không có trong gói) chỉ cho bộ Nháp chưa có lượt làm nào; mặc định là **Thêm và cập nhật**.

## 5. Thư viện media và mã media

- Mã media là chuỗi `M{id}` của `media_assets`, hiện trong CMS để người soạn chép vào Excel.
- Thêm màn **Thư viện media** trong CMS: tải lên ảnh, audio, video (dùng API tải lên hiện có), tìm theo tên file và loại, xem trước, chép mã. Cần thêm API liệt kê, tìm (`GET /api/admin/cms/media?kind=&q=`, phân trang) và trường tên gốc của file.
- **Link ngoài:** người soạn dán URL vào thư viện, nhận mã như file tải lên.
  - YouTube: lưu link (như video nhóm hiện có, D-156).
  - Ảnh, audio từ URL: máy chủ tải về một lần rồi xử lý như file tải lên (đổi WebP, giới hạn cỡ). Chặn SSRF: chỉ `https`, chặn địa chỉ nội bộ và IP riêng, timeout, giới hạn dung lượng, kiểm MIME thật. Lý do: link ngoài có thể chết hoặc đổi nội dung sau khi học viên đã làm (D-204 Q1).
- Đã làm ở PR 7d; chi tiết API, giới hạn và cấu hình ở `bulk-import-package.md` mục 5.
- Khi nhập: mã không tồn tại, sai loại (ví dụ ảnh ở chỗ cần audio) hoặc chưa READY thì lỗi dòng.

## 6. Bộ chuyển đổi

### 6.1. Excel (định dạng mới, thay mẫu hiện tại)
- Sheet `Hướng dẫn`, `Phần`, `Nhóm`, mỗi kiểu chuẩn một sheet (biến thể là một cột), tên sheet là nhãn kiểu tiếng Việt, mã kiểu và phiên bản ở cột ẩn (D-193).
- Cột chung mọi sheet câu: Khóa câu · Nhóm (khóa) · Thứ tự · Đề · Giải thích · Thẻ · Media (`mã|vai trò|cỡ|mô tả`, nhiều media ngăn bằng xuống dòng).
- Cột riêng theo dạng giữ như bộ mẫu hiện tại (`question-editor-spec` 5.3), thêm cột cho các dạng mới. Lựa chọn có ảnh: cột "Ảnh A" (`mã|mô tả|cỡ|vị trí`) cạnh cột "Lựa chọn A".
- Dạng Đọc to từ (D-240, thêm sau D-202): sheet riêng với cột Từ và Chuỗi âm (trống thì tra CMUdict); chi tiết ở `bulk-import-package.md` mục 8.
- Sheet `Phần`: Khóa · Tên · Bài đọc (HTML đơn giản) · Audio (mã) · Số lần nghe · Thứ tự. Sheet `Nhóm`: Khóa · Phần · Bố cục · Đề nhóm · Audio · Video · Thứ tự.
- File mẫu tải về có 2–3 dòng ví dụ mỗi dạng. Không đọc file mẫu cũ: hệ thống chưa đưa vào sử dụng nên bỏ hẳn mẫu cũ, bảng tên cũ và bí danh mã cũ (D-204).

### 6.2. Dán nhanh
- Giữ cú pháp hiện có, đổi đầu ra sang gói chuẩn. Không mở rộng thêm dạng ở giai đoạn này.

### 6.3. JSON
- Đúng gói ở mục 3. Dành cho kỹ thuật và **dữ liệu demo**: thay dần seed SQL (`db/demo`, phần đang để ngoài git) bằng file JSON nhập qua API, để staging nạp được demo mà không cần file SQL riêng trên máy. Có thể dùng lại `Backend/demo-curriculum/build.mjs` để sinh JSON thay vì SQL.

## 7. Luồng

1. **Chọn nguồn và bộ đích.** Chọn Excel, Dán nhanh hoặc JSON; tải mẫu; chọn chế độ (Thêm và cập nhật, hoặc Thay thế nếu được).
2. **Tải lên / dán.** Backend chuyển sang gói, kiểm từng dòng bằng bộ luật CMS. Không ghi gì vào CSDL ở bước này (kể cả `prompt_hash` của câu cũ, mục 11 lỗi b).
3. **Xem trước.** Bảng mỗi dòng một mục (Phần, Nhóm, Câu): sheet, dòng, khóa, dạng, hành động (Tạo / Cập nhật / Bỏ qua), trạng thái, lỗi theo cột bằng tiếng Việt. Lọc "Chỉ dòng lỗi", "Bỏ dòng này", cảnh báo trùng. Banner tổng kết "42 tạo, 5 cập nhật, 3 lỗi". Sửa tại chỗ bằng biểu mẫu CMS: giai đoạn 2.
4. **Xác nhận.** Mặc định chỉ ghi khi mọi dòng hợp lệ; tùy chọn bỏ qua dòng lỗi. Bỏ qua một Nhóm lỗi thì các câu của nhóm đó cũng bị bỏ. Ghi trong **một transaction**, khóa bộ như hiện tại.
5. **Kết quả.** Số câu tạo, cập nhật, bỏ; báo cáo lỗi tải về dạng Excel; mở bộ câu.
6. **Lịch sử và hoàn tác.** Hoàn tác lô: câu tạo mới chưa có lượt làm thì xóa, đã có lượt làm thì lưu trữ (như hiện tại); câu được cập nhật thì khôi phục bản trước lô (lưu ảnh chụp trước khi cập nhật trong lô).

Luồng lỗi: file sai định dạng, quá cỡ, zip bomb, quá số dòng → 400 với thông báo rõ; bộ đang có lô khác chạy → 409; mất kết nối khi nhập nền → lô vẫn chạy, quay lại xem tiến độ trong lịch sử.

## 8. Chạy nền cho bộ lớn

- Dưới ngưỡng (mặc định 500 dòng, chỉnh được) chạy ngay trong request như hiện tại.
- Trên ngưỡng: tạo bản ghi `import_jobs` (trạng thái QUEUED, RUNNING, DONE, FAILED) và chạy bằng worker theo mẫu `RegradeWorker` (hàng đợi bảng PostgreSQL, `SKIP LOCKED`). Web hỏi tiến độ định kỳ. Vẫn ghi một transaction cho cả lô, nên lỗi giữa chừng không để lại dữ liệu dở.

## 9. Xuất bộ ra Excel

- `GET /api/admin/cms/banks/{id}/export.xlsx`: đúng định dạng 6.1, có khóa câu, mã media. Quyền `cms.content`. Xuất xong sửa rồi nhập lại vào cùng bộ để cập nhật.
- Xuất JSON cùng gói: giai đoạn 2.

## 10. Giới hạn, quyền, bảo mật

- Mọi con số có mặc định và chỉnh được (`ImportProperties`): cỡ file (hiện 2 MB, đề xuất nâng 10 MB vì đủ các sheet), số dòng mỗi lô, ngưỡng chạy nền, số lô lịch sử.
- Quyền `cms.content` như hiện tại; audit `IMPORT`, `UNDO_IMPORT`, thêm `EXPORT_BANK` và chi tiết số câu tạo, cập nhật.
- HTML trong gói qua cùng bộ lọc với CMS. Không tin `id` trong gói, chỉ tin `key` trong phạm vi bộ đích. Bộ đích phải thuộc quyền soạn của người nhập.

## 11. Lỗi và mâu thuẫn phát hiện khi khảo sát

a. **Hoàn tác có thể lỗi FK:** `QuestionRepository` (khoảng dòng 62–73) liệt kê bảng có FK tới `questions` để biết câu đã dùng, nhưng thiếu `attempt_question_checks`, `attempt_questions`, `script_views`. Câu chỉ có dữ liệu ở các bảng này sẽ bị coi là chưa dùng và bị xóa khi hoàn tác. Chưa kiểm chứng bằng test. Nên sửa riêng trước, độc lập với đặc tả này.
b. Xem trước có `@Transactional` và ghi `prompt_hash` cho câu cũ dù chú thích nói không ghi gì. Mức nhẹ.
c. `question-editor-spec` 5.4 đề xuất "hoàn tác khi chưa có bài nộp", còn `question-data-design` mục 9 và code là "hoàn tác luôn". Đặc tả này theo code (mục 7.6).
d. `prompt_hash` không gồm lựa chọn: câu cùng đề khác đáp án bị báo trùng. Đề xuất giữ là cảnh báo, không chặn.
e. Nhập hiện không kiểm trạng thái bộ (Nháp hay Đã xuất bản).

## 12. Giai đoạn

| Giai đoạn | Nội dung |
|---|---|
| 1 | Gói chuẩn và endpoint; khóa ổn định, nhập lại cập nhật; Phần, Nhóm; đủ 12 kiểu chuẩn trong Excel mới; mã media và thư viện media (tải file, link ngoài: PR 7d); JSON; xuất Excel; báo cáo lỗi Excel |
| 2 | Chạy nền; sửa tại chỗ ở bước xem trước; chế độ Thay thế; xuất JSON |
| 3 | Nhập từ Word |

Ước lượng ngày công làm sau khi chủ dự án duyệt đặc tả.

## 13. Câu hỏi chờ chủ dự án

Đã trả lời 2026-12-11 (D-204):

- Q1. Link ảnh, audio ngoài: máy chủ **tải về lưu nội bộ** vào thư viện media, câu chỉ giữ mã media.
- Q2. Bộ **đã xuất bản**: được thêm và cập nhật câu chưa có lượt làm; Thay thế chỉ với bộ Nháp.
- Q3. File mẫu cũ: **không giữ**. Hệ thống chưa đưa vào sử dụng nên bỏ hẳn mẫu cũ, bảng tên cũ, bí danh mã cũ.
- Q4. Bộ lớn nhất **dưới 500 câu**: nhập trực tiếp ở giai đoạn 1, chạy nền để giai đoạn 2.
