# Gói nhập câu hỏi `pps-bank/1` (PR 7b)

Phiên bản 2026-12-12. Mô tả gói JSON **như code đang chạy** sau PR 7b (D-195, D-202, D-204, D-205). Đặc tả gốc: `bulk-import-spec.md`; chỗ lệch PRD/SRS thì PRD/SRS đúng. Ví dụ ở mục 3 của đặc tả còn dùng tên cũ (`type: "MCQ"`, `layout` dạng chuỗi, `promptHtml` ở nhóm); tài liệu này dùng tên thật của code.

## 1. Gói là gì

Một file JSON (hoặc thân request ở bước xác nhận) gồm ba danh sách: Phần, Nhóm, Câu. Excel và Dán nhanh cũng chuyển về gói này (chỉ có câu, không khóa) rồi dùng chung bộ kiểm và bộ ghi. Danh sách thiếu hoặc `null` coi như rỗng.

```json
{
  "format": "pps-bank/1",
  "parts": [
    { "key": "P1", "title": "Part 1", "passageHtml": "<p>...</p>", "audio": "M42", "playLimit": 1, "sortOrder": 1 }
  ],
  "groups": [
    { "key": "G1", "part": "P1", "title": "Questions 1-3" },
    { "key": "T1", "title": "Dam facts", "passageHtml": "<p>...</p>",
      "layout": { "kind": "TABLE", "header": ["Item", "Detail"], "rows": [["Built in", "{q1}"], ["Height", "{q2} metres"]] } }
  ],
  "questions": [
    { "key": "Q001", "group": "G1", "type": "CHOICE_ONE", "prompt": "Which picture ...",
      "choices": [
        { "label": "A", "content": "Xe buýt", "image": { "media": "M57", "alt": "Xe buýt", "size": "MD", "pos": "center" }, "isCorrect": true },
        { "label": "B", "content": "Tàu", "isCorrect": false }
      ],
      "explanation": "...", "tags": ["RELATIVE_CLAUSE"],
      "media": [ { "media": "M58", "role": "DIAGRAM", "size": "MD", "alt": "Sơ đồ" } ] },
    { "key": "Q002", "group": "T1", "type": "GAP_FILL", "variant": "TABLE", "prompt": "p",
      "payload": { "slot": "q1", "mode": "TYPE" }, "answerKey": { "accepted": ["1990"] } }
  ]
}
```

## 2. Trường

**Phần và Nhóm** (cùng một dạng; Phần là nhóm cấp trên):

| Trường | Ý nghĩa |
|---|---|
| `key` | Bắt buộc với JSON. `[A-Za-z0-9._-]`, tối đa 64 ký tự, duy nhất trong gói và trong bộ (Phần và Nhóm dùng chung không gian khóa). |
| `part` | Chỉ ở `groups[]`: khóa Phần cha (trong gói hoặc đã có trong bộ). Phần không được có `part`. |
| `title`, `instruction`, `passageHtml`, `transcriptHtml` | Như CMS soạn nhóm. HTML qua cùng bộ lọc với CMS. |
| `audio`, `video` | Mã media `M{id}` (mục 5). |
| `youtube`, `videoDurationSec` | Video YouTube của nhóm (D-156). |
| `layout` | Đối tượng bố cục IELTS như CMS (`kind` TABLE, NOTE, OPTIONS, MAP...). |
| `playLimit`, `sortOrder` | Như CMS. |

Nhóm con của Phần không có bài đọc, audio, script hay video riêng (nội dung chung đặt ở Phần), giống CMS.

**Câu:**

| Trường | Ý nghĩa |
|---|---|
| `key` | Bắt buộc với JSON, quy tắc như trên, duy nhất trong bộ. |
| `group` | Khóa Nhóm hoặc Phần chứa câu. Bỏ trống: câu không nhóm. |
| `type`, `variant` | 11 kiểu chuẩn D-202 nhập được: CHOICE_ONE, CHOICE_MANY, TRUE_FALSE, GAP_FILL, MATCH, ORDER, FIX_ERROR, REWRITE, WRITING, SPEAKING, PICK_IN_TEXT. SPEAKING_REFLEX báo "Bộ phản xạ nói soạn trong CMS". |
| `prompt`, `promptHtml`, `explanation`, `instruction`, `transcriptExcerpt`, `skill` | Như CMS. |
| `payload`, `answerKey` | Đúng cấu trúc CMS lưu cho từng kiểu (`question-type-standard.md`). |
| `choices[]` | `label`, `content` hoặc `contentHtml`, `isCorrect`, `explanation`, `image` (D-196). |
| `choices[].image` | `media` (mã ảnh), `alt` bắt buộc, `size` SM, MD, LG (mặc định MD), `pos` center, top, bottom, left, right (mặc định center). Backend ghép thành `<img data-asset-id alt data-size data-pos>` trước nội dung lựa chọn. |
| `tags` | Mã yếu tố ngữ pháp (`grammar_elements.code`). |
| `topicTags` | Thẻ chủ đề như CMS. |
| `media[]` | Ảnh của câu (D-134): `media`, `role` INLINE hoặc DIAGRAM, `size` SM, MD, LG, FULL, `alt` bắt buộc. |

Trường lạ (ví dụ `id`, `bankId`) làm file bị từ chối: gói không trỏ thẳng vào bản ghi theo id, chỉ theo `key` trong bộ đích.

## 3. API

Quyền `cms.content` cho mọi đường dẫn; thiếu quyền 403, chưa đăng nhập 401.

| Việc | Gọi |
|---|---|
| Xem trước | `POST /api/admin/cms/banks/{id}/imports/preview`, multipart `file` đuôi `.json` (hoặc `.xlsx`, hoặc `text` dán nhanh). Không ghi gì vào CSDL. |
| Xác nhận | `POST /api/admin/cms/banks/{id}/imports` thân `{ "source": "JSON", "mode": "ALL_OR_NOTHING" | "SKIP_INVALID", "pkg": {...}, "skip": ["groups[0]", "questions[3]"] }`. Server kiểm lại từ đầu, ghi trong một transaction và khóa bộ. |
| Lịch sử | `GET /api/admin/cms/banks/{id}/imports` (`questionCount` = tạo + cập nhật, `updatedCount`). |
| Hoàn tác | `POST /api/admin/cms/imports/{batchId}/undo`. |

Xem trước trả mỗi mục một dòng: `kind` PART, GROUP, QUESTION; `key`; `ref` (vị trí trong gói, ví dụ `questions[3]`); `action` CREATE, UPDATE, SKIP; `valid`; `errors[]` theo trường. Tổng: `created`, `updated`, `skipped`, `invalid`.

`skip` là danh sách `ref` người dùng bỏ qua. Bỏ một Nhóm hay Phần thì câu và nhóm con của nó báo "Nhóm X bị bỏ qua" / "Phần X bị bỏ qua".

## 4. Nhập lại và hoàn tác (D-205)

| Trường hợp | Kết quả |
|---|---|
| `key` chưa có trong bộ | CREATE |
| `key` đã có, nội dung không đổi | SKIP; cả gói không đổi gì thì 400 `import_empty` "Không có gì thay đổi" |
| `key` đã có, câu chưa có học viên dùng | UPDATE tại chỗ (giữ id). Đổi phần chấm thì tăng `answer_version`; chỉ sửa chữ đề thì không. Đổi kiểu câu được. |
| `key` đã có, câu đã có học viên dùng, nội dung đổi | Lỗi "Câu đã có học viên làm, sửa trong CMS" |
| Nhóm có câu đã có học viên dùng, đổi bài đọc, audio, bố cục, video | Lỗi "Nhóm có câu đã có học viên làm: không đổi bài đọc, audio, bố cục, video" |
| Câu trong bộ không có trong gói | Giữ nguyên |

"Đã có học viên dùng" là một điều kiện chung `QuestionUsage.USED` cho sửa câu CMS, nhập lại, hoàn tác và chặn xóa nhánh (`ContentBlockers`): có dòng ở `student_answers`, `writing_sessions`, `speaking_submissions`, `assignments`, `regrade_runs`, `attempt_question_checks`, `attempt_questions`, `script_views`. Test `QuestionUsageCoverageTest` đỏ khi migration thêm bảng có khóa ngoại tới `questions` mà chưa đưa vào điều kiện.

Trước khi cập nhật, lô lưu ảnh chụp bản cũ vào `import_batch_snapshots`. Hoàn tác:

- Câu tạo trong lô: chưa ai dùng thì xóa, đã dùng thì lưu trữ (`archived_at`).
- Câu cập nhật trong lô: khôi phục nội dung, lựa chọn, thẻ, media, `answer_version` từ ảnh chụp; câu đã có học viên dùng sau lô thì giữ bản đã nhập (`keptUpdated`).
- Nhóm cập nhật: khôi phục, trừ nhóm có câu đã có học viên dùng. Nhóm, Phần tạo trong lô: xóa khi không còn câu hay nhóm con.
- Hoàn tác lần hai: 409 `import_already_undone`.

## 5. Mã media

`M{id}` của `media_assets`, chữ M hoa và số dương (ví dụ `M42`). Sai dạng: "Mã media phải có dạng M{số}, ví dụ M42". Mã không có, chưa READY hoặc sai loại (ảnh ở chỗ cần audio) là lỗi của trường đó (`audio`, `video`, `choices[i].image.media`, `media`). Ảnh lựa chọn không dùng được: "Ảnh M{id} không tồn tại hoặc chưa sẵn sàng". Thư viện media để chép mã là PR 7d, chưa làm.

## 6. Lỗi nhóm kéo theo câu

- Phần lỗi: nhóm con báo "Phần X có lỗi nên nhóm này bị bỏ".
- Nhóm lỗi: câu của nhóm báo "Nhóm X có lỗi nên câu này bị bỏ".
- Khóa trỏ tới không có: "Không tìm thấy Phần có khóa X" / "Không tìm thấy nhóm có khóa X". Khóa Phần, Nhóm của bộ khác không tra được.
- Nhóm lồng hai cấp: "Chỉ một cấp: Phần không nằm trong Phần khác".
- Bố cục IELTS kiểm như CMS: chỗ trống không có trong layout, chỗ trống đã có câu khác, kiểu cần nhóm mà không có nhóm, khóa học không phải IELTS (D-161).

`ALL_OR_NOTHING` có lỗi thì 400 `import_has_errors`, không ghi gì. `SKIP_INVALID` ghi phần hợp lệ và trả `skipped[]` (ref và lỗi).

## 7. Giới hạn và bảo mật

| Kiểm | Kết quả |
|---|---|
| File lớn hơn `app.import.max-file-bytes` (2 MB) | 400 `import_file_too_large`, chặn trước khi đọc |
| Thân bước xác nhận lớn hơn `app.import.max-confirm-bytes` (4 MB) | 400 `import_too_large`, chặn trước khi đọc |
| JSON sai cú pháp, có dữ liệu thừa sau gói, lồng quá 40 tầng, chuỗi quá 200.000 ký tự, số quá 30 chữ số, trường lạ, `null` | 400 `import_json` |
| `format` khác `pps-bank/1` hoặc thiếu | 400 `import_format` |
| Quá `max-rows` (500) câu | 400 `import_too_many_rows` |
| Quá `max-groups` (200) Phần + Nhóm | 400 `import_too_many_groups` |
| Bộ kiểm tra đầu vào | 400; bộ không có: 404 |

Bước xác nhận đọc thân request qua `ConfirmBodyConverter`, cùng trần với file: lồng 40 tầng tính trong gói (41 kể cả trường `pkg` bao ngoài), chuỗi 200.000 ký tự, số 30 chữ số, lỗi trả 400 `import_json`. Thân request lớn hơn `app.import.max-confirm-bytes` (mặc định 4 MB) trả 400 `import_too_large`, chặn theo `Content-Length` trước khi đọc, và đếm khi đọc nếu thân gửi kiểu chunked. Trần dung lượng rộng hơn file vì gói gửi lại do server dựng ở bước xem trước (có cả trường rỗng), còn dòng Excel đã giải nén lớn hơn file xlsx. Bước xác nhận không từ chối trường lạ như khi tải file. Chỉ người có `cms.content` gọi được.

## 8. Test (PostgreSQL 17, Testcontainers)

| Lớp | Phủ |
|---|---|
| `ImportPackageTypesTest` | 11 kiểu tạo được kèm khóa, SPEAKING_REFLEX bị chặn, xem trước không ghi gì (kể cả `prompt_hash`), khóa bắt buộc và trùng, Dán nhanh vẫn tạo câu không khóa |
| `ImportPackageLayoutTest` | Phần, Nhóm, câu liên kết theo khóa; lỗi tham chiếu; bố cục TABLE IELTS; khóa học không phải IELTS; nhóm lỗi kéo theo câu và `SKIP_INVALID`; bỏ qua nhóm theo `skip` |
| `ImportPackageReimportTest` | Cập nhật và `answer_version`, SKIP, `import_empty`, đổi kiểu câu, chặn câu đã dùng trên đủ 8 bảng, nhóm đã dùng, hoàn tác khôi phục và xóa, giữ bản nhập khi đã có học viên làm, lịch sử |
| `ImportPackageMediaTest` | Audio nhóm, ảnh lựa chọn, ảnh câu: sai dạng, không có, chưa READY, sai loại, thiếu mô tả, cỡ và vị trí sai |
| `ImportPackageSecurityTest`, `ConfirmBodyConverterTest` | File và thân bước xác nhận quá cỡ (kể cả chunked), lồng sâu, chuỗi dài, số dài ở cả hai bước, gói sâu đúng 40 tầng qua được cả hai bước, JSON hỏng, trường lạ, giới hạn số mục, nguồn sai, phân quyền 401/403, cách ly giữa các bộ, bộ đầu vào và bộ không có |
| `QuestionUsageCoverageTest`, `CmsDeleteBranchTest` | Điều kiện "đã dùng" đủ bảng; chấm lại không có lượt làm vẫn chặn xóa nhánh |

## 9. Chưa làm

PR 7c: Excel định dạng mới, file mẫu mới, xuất `export.xlsx` gán `Q{id}`, audit `EXPORT_BANK`. PR 7d: thư viện media, link ngoài. Sau đó: chạy nền cho bộ lớn, chế độ Thay thế, xuất JSON.
