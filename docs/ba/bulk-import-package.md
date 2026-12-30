# Gói nhập câu hỏi `pps-bank/1` (PR 7b, 7c, 7d)

Phiên bản 2026-12-12. Mô tả gói JSON và file Excel **như code đang chạy** sau PR 7c (D-195, D-202, D-204, D-205). Đặc tả gốc: `bulk-import-spec.md`; chỗ lệch PRD/SRS thì PRD/SRS đúng. Ví dụ ở mục 3 của đặc tả còn dùng tên cũ (`type: "MCQ"`, `layout` dạng chuỗi, `promptHtml` ở nhóm); tài liệu này dùng tên thật của code.

## 1. Gói là gì

Một file JSON (hoặc thân request ở bước xác nhận) gồm ba danh sách: Phần, Nhóm, Câu. Excel (đủ Phần, Nhóm, Câu, khóa câu tùy chọn, mục 8) và Dán nhanh (chỉ có câu, không khóa) cũng chuyển về gói này rồi dùng chung bộ kiểm và bộ ghi. Danh sách thiếu hoặc `null` coi như rỗng.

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
| `type`, `variant` | 12 kiểu nhập được: 11 kiểu chuẩn D-202 (CHOICE_ONE, CHOICE_MANY, TRUE_FALSE, GAP_FILL, MATCH, ORDER, FIX_ERROR, REWRITE, WRITING, SPEAKING, PICK_IN_TEXT) và PRONOUNCE_WORD (D-240). SPEAKING_REFLEX báo "Bộ phản xạ nói soạn trong CMS". |
| `prompt`, `promptHtml`, `explanation`, `instruction`, `transcriptExcerpt`, `skill` | Như CMS. |
| `payload`, `answerKey` | Đúng cấu trúc CMS lưu cho từng kiểu (`question-type-standard.md`). PRONOUNCE_WORD: `payload.phones` để trống thì máy chủ tra CMUdict theo `payload.word`, cả gói tra một lượt; từ không có trong từ điển và không có `phones` thì báo lỗi dòng ở `payload.phones`. |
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
| Xem trước | `POST /api/admin/cms/banks/{id}/imports/preview`, multipart `file` đuôi `.json` (hoặc `.xlsx`, hoặc `text` dán nhanh); kèm part JSON `media` khi ô media ghi tên file (mục 5). Không ghi gì vào CSDL. |
| Xác nhận | `POST /api/admin/cms/banks/{id}/imports` thân `{ "source": "JSON" | "EXCEL", "mode": "ALL_OR_NOTHING" | "SKIP_INVALID", "pkg": {...}, "skip": ["groups[0]", "questions[3]"] }`. Server kiểm lại từ đầu, ghi trong một transaction và khóa bộ. Dán nhanh gửi `rows` thay cho `pkg`; gửi cả hai trả 400. |
| Tải mẫu | `GET /api/admin/cms/import/templates.xlsx?type=` (bỏ `type` thì đủ 12 dạng). |
| Xuất bộ | `GET /api/admin/cms/banks/{id}/export.xlsx` (mục 8). |
| Lịch sử | `GET /api/admin/cms/banks/{id}/imports` (`questionCount` = tạo + cập nhật, `updatedCount`). |
| Hoàn tác | `POST /api/admin/cms/imports/{batchId}/undo`. |

Xem trước trả mỗi mục một dòng: `kind` PART, GROUP, QUESTION; `key`; `ref` (vị trí trong gói, ví dụ `questions[3]`); `action` CREATE, UPDATE, SKIP; `valid`; `errors[]` theo trường. Tổng: `created`, `updated`, `skipped`, `invalid`.

`skip` là danh sách `ref` người dùng bỏ qua. Bỏ một Nhóm hay Phần thì câu và nhóm con của nó báo "Nhóm X bị bỏ qua" / "Phần X bị bỏ qua".

## 4. Nhập lại và hoàn tác (D-205)

| Trường hợp | Kết quả |
|---|---|
| `key` chưa có trong bộ | CREATE |
| `key` đã có, câu đang ẩn do hoàn tác lô trước, nội dung không đổi | UPDATE: câu hiện lại, giữ nguyên dữ liệu học viên. Hoàn tác lô này thì câu ẩn lại. |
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
- Câu thuộc nhóm đã bị xóa trong CMS sau lô: khôi phục nội dung, để câu không thuộc nhóm nào.
- Lô mới hơn chưa hoàn tác đã cập nhật cùng câu hoặc nhóm: 409 `import_undo_order`, thông báo ghi giờ của lần nhập cần hoàn tác trước (D-209).
- Hoàn tác lần hai: 409 `import_already_undone`.

## 5. Mã media

`M{id}` của `media_assets`, chữ M hoa và số dương (ví dụ `M42`). Sai dạng: "Mã media phải có dạng M{số}, ví dụ M42". Mã không có, chưa READY hoặc sai loại (ảnh ở chỗ cần audio) là lỗi của trường đó (`audio`, `video`, `choices[i].image.media`, `media`). Ảnh lựa chọn không dùng được: "Ảnh M{id} không tồn tại hoặc chưa sẵn sàng". Cột `Video` của nhóm nhận cả mã của một link YouTube trong thư viện: khi nhập, nhóm lưu link YouTube đó, thời lượng lấy theo thư viện nếu không điền; điền cả `Video` và `YouTube` là lỗi "Nhóm chỉ có một video".

**Tên file thay cho mã (D-252):** ô `Media`, `Ảnh A`, `Audio`, `Video` ghi được tên file hoặc đường dẫn tương đối (`audio/part1.mp3`). Xem trước trả `mediaFiles` là các tên chưa có mã; giao diện ghép với file hoặc thư mục người soạn chọn, tải lên thư viện, rồi gọi xem trước lại kèm part `media` dạng `{ "audio/part1.mp3": 42 }`. Gói trả về đã đổi sang `M42` nên bước xác nhận không đổi. File chưa có trong bảng: lỗi "Chưa chọn file ... trong các file media". Ảnh trong `Bố cục (JSON)` vẫn dùng id. File đã tải lên nhưng không xác nhận nhập vẫn nằm trong thư viện.

### 5.1. Thư viện media (PR 7d)

Màn CMS **Thư viện media** (`/quan-tri/cms/thu-vien-media`, quyền `cms.content`): tải lên ảnh, audio, video mp4 qua API tải lên có sẵn, dán link, tìm theo tên hoặc mã, lọc loại, xem trước, chép mã `M{id}`.

- `GET /api/admin/cms/media?kind=&q=&limit=&cursor=`: media READY, mới nhất trước, phân trang cursor (`limit` mặc định 30, tối đa 100). `kind` là IMAGE, AUDIO, VIDEO, YOUTUBE. `q` (tối đa 200 ký tự) tìm trong tên file gốc không phân biệt hoa thường, `%` và `_` là ký tự thường; `q` dạng `M42` hoặc `42` tìm cả theo mã. Mỗi mục: `id`, `code`, `kind`, `mime`, `originalName`, `sizeBytes`, `width`, `height`, `durationMs`, `youtubeId`, `sourceUrl`, `createdAt`, `url` (link xem tạm thời, YouTube thì null).
- Xin permit tải lên (`POST /media/images|audio|video`) nhận thêm `fileName`; máy chủ bỏ đường dẫn, ký tự điều khiển, cắt 255 ký tự rồi lưu vào `original_name`.
- `POST /api/admin/cms/media/external` thân `{ url, name?, durationSec? }`, trả mục thư viện (201):
  - Link YouTube (`youtube.com`, `youtu.be`): lưu media loại YOUTUBE (chỉ mã video, không tải gì), `durationSec` tùy chọn. Link khác mà gửi `durationSec` thì lỗi 400.
  - Link khác: máy chủ tải về một lần. Loại xác định bằng chữ ký byte, không tin Content-Type: ảnh JPEG, PNG, GIF, WebP đổi WebP như ảnh tải lên (giới hạn cỡ ảnh như cũ); audio MP3, M4A, WAV, OGG lưu nguyên. Còn lại `external_type_unsupported`. Tên mặc định là tên file cuối đường dẫn.
  - Chặn SSRF: chỉ `https` cổng 443, không chứa thông tin đăng nhập; mọi IP của tên miền phải là IP công khai (chặn loopback, mạng riêng, link-local gồm `169.254.169.254`, CGNAT, multicast, dải dành riêng, IPv6 ULA/link-local, IPv4 nhúng trong IPv6). Kết nối dùng đúng IP đã kiểm (chống DNS rebinding), tự đi tối đa 3 lần chuyển hướng và kiểm lại từng đích, không dùng proxy hệ thống, không giải nén.
  - Mã lỗi: `external_url_invalid`, `external_url_blocked`, `external_host_unknown`, `external_too_many_redirects`, `external_timeout`, `external_too_large`, `external_fetch_failed`, `external_type_unsupported`, `image_invalid`.
  - Cấu hình `app.media.external.*`: `connect-timeout` 5s, `read-timeout` 10s, `total-timeout` 30s, `max-redirects` 3, `max-bytes` 20 MB.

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
| Bộ kiểm tra đầu vào (D-252) | Nhập được, cần thêm quyền `cms.manage` (thiếu: 404); Phần, Nhóm như bộ khác. Câu thiếu kỹ năng hoặc sai dạng: lỗi dòng. Nhóm có video thì chưa xuất bản được. Đề đang xuất bản mà nhập hoặc hoàn tác xong không còn đạt luật xuất bản: 409 `placement_published_invalid`, không ghi gì. Bộ không có: 404 |

Bước xác nhận đọc thân request qua `ConfirmBodyConverter`, cùng trần với file: lồng 40 tầng tính trong gói (41 kể cả trường `pkg` bao ngoài), chuỗi 200.000 ký tự, số 30 chữ số, lỗi trả 400 `import_json`. Thân request lớn hơn `app.import.max-confirm-bytes` (mặc định 4 MB) trả 400 `import_too_large`, chặn theo `Content-Length` trước khi đọc, và đếm khi đọc nếu thân gửi kiểu chunked. Trần dung lượng rộng hơn file vì gói gửi lại do server dựng ở bước xem trước (có cả trường rỗng), còn dòng Excel đã giải nén lớn hơn file xlsx. Bước xác nhận không từ chối trường lạ như khi tải file. Chỉ người có `cms.content` gọi được.

## 8. Excel và xuất bộ (PR 7c)

**Sheet.** File gồm `Hướng dẫn`, `Phần`, `Nhóm`, rồi mỗi dạng chuẩn một sheet tên tiếng Việt (12 dạng gồm Đọc to từ, không có SPEAKING_REFLEX). Hệ thống nhận sheet theo mã ẩn ở cột 99 của dòng tiêu đề (`pps:type=CHOICE_ONE;v=4`, `pps:sheet=PARTS;v=4`), không theo tên sheet, nên đổi tên sheet vẫn nhập được. Sheet `Hướng dẫn` bị bỏ qua khi nhập. File mẫu cũ (`v=3`) báo "Mã dạng hoặc phiên bản trong mẫu không hợp lệ, hãy tải file mẫu mới".

**Cột sheet câu.** Đầu: `Khóa câu`, `Nhóm`, `Thứ tự`, `Đề`. Giữa: cột riêng của dạng (lựa chọn A..J kèm cột `Ảnh A..J`, đáp án, cặp nối, đoạn điền...). Cuối: `Biến thể`, `Giải thích`, `Thẻ` (mã yếu tố ngữ pháp), `Thẻ chủ đề`, `Kỹ năng`, `Media`, `Dữ liệu (JSON)`.
- `Khóa câu` tùy chọn: có thì nhập lại cùng khóa là cập nhật, trống thì luôn tạo câu mới.
- `Nhóm` là khóa của Nhóm hoặc Phần (trong file hoặc đã có trong bộ).
- Ô ảnh lựa chọn: `mã|mô tả|cỡ|vị trí`, ví dụ `M12|Một con mèo|SM|center`. Ô `Media`: mỗi ảnh một dòng `mã|vai trò|cỡ|mô tả`, ví dụ `M58|DIAGRAM|LG|Sơ đồ`.
- `Dữ liệu (JSON)`: `{"payload", "answerKey", "choices", "instruction", "transcriptExcerpt"}` theo gói; có thì bỏ qua các cột riêng của dạng. Dùng cho câu mà cột riêng không diễn tả được.
- Dạng có đề mặc định (Sắp xếp, Tìm lỗi sai, Viết lại câu, Đọc to từ...) coi `Đề` là đề ghi đè; để trống thì dùng đề mặc định. Dạng Điền chỗ trống có thêm cột `Đoạn`.
- Sheet `Đọc to từ` (D-240): cột `Từ` bắt buộc, `Chuỗi âm` tùy chọn (ARPAbet, trống thì tra CMUdict). File xuất ghi chuỗi âm đang lưu nên nhập lại là Bỏ qua. Bộ chế độ thi và đề đầu vào không nhận dạng này.

**Cột sheet Phần, Nhóm.** `Khóa` (bắt buộc), `Phần` (chỉ sheet Nhóm), `Tên`, `Đề nhóm`, `Bài đọc`, `Lời thoại`, `Audio`, `Số lần nghe`, `Video`, `YouTube`, `Thời lượng video (giây)`, `Bố cục (JSON)`, `Thứ tự`. Media dùng mã `M{số}` như mục 5.

**Xem trước.** Excel trả `pkg` như JSON; `ref` là vị trí trong gói, dòng hiện `sheet` và số dòng. Lỗi đọc ô (thiếu đáp án, mã media sai dạng, JSON hỏng, trường lạ trong ô JSON) báo theo dòng và vẫn giữ khóa câu. Xác nhận gửi lại `pkg` kèm `skip`. Bộ ghi vẫn nhận `rows` từ Excel kiểu cũ để không vỡ client cũ.

**File mẫu.** Mỗi dạng 2–3 dòng ví dụ nhập được ngay, khóa `VD-{DẠNG}-{n}` để nhập lại file mẫu thì bỏ qua thay vì tạo trùng. Mẫu đủ dạng có thêm Phần `P1` và Nhóm `G1` (các ví dụ Trắc nghiệm một đáp án nằm trong `G1`).

**Xuất bộ** (`GET .../export.xlsx`, quyền `cms.content`; bộ không có hoặc id sai trả 404):
- Ghi đúng định dạng trên, gồm Phần, Nhóm và câu chưa lưu trữ. Không xuất câu SPEAKING_REFLEX (không nhập được), sheet Hướng dẫn ghi số câu bị bỏ.
- Câu, Phần, Nhóm chưa có khóa được gán và **lưu** mã `Q{id}`, `P{id}`, `G{id}` (trùng khóa sẵn có thì thêm `-2`, `-3`). Lần xuất sau giữ nguyên mã. Vì vậy endpoint GET này có ghi CSDL.
- Mỗi dòng được kiểm bằng cách nhập thử (không ghi): cột riêng không dựng lại đúng câu thì dùng cột `Dữ liệu (JSON)`.
- Nhập lại file vừa xuất mà không sửa gì thì mọi mục là Bỏ qua (`import_empty`); sửa ô nào thì câu đó là Cập nhật.
- Bộ vượt trần một lần nhập (`max-rows`, `max-groups`) vẫn xuất đủ, sheet Hướng dẫn nhắc chia thành nhiều file khi nhập lại.
- Ghi audit `EXPORT_BANK` (đích là bộ; `after_value` gồm số câu, phần, nhóm, số khóa vừa gán, số dòng dùng cột JSON).

## 9. Test (PostgreSQL 17, Testcontainers)

| Lớp | Phủ |
|---|---|
| `ImportPackageTypesTest` | 11 kiểu tạo được kèm khóa, SPEAKING_REFLEX bị chặn, xem trước không ghi gì (kể cả `prompt_hash`), khóa bắt buộc và trùng, Dán nhanh vẫn tạo câu không khóa |
| `ImportPackageLayoutTest` | Phần, Nhóm, câu liên kết theo khóa; lỗi tham chiếu; bố cục TABLE IELTS; khóa học không phải IELTS; nhóm lỗi kéo theo câu và `SKIP_INVALID`; bỏ qua nhóm theo `skip` |
| `ImportPackageReimportTest` | Cập nhật và `answer_version`, SKIP, `import_empty`, đổi kiểu câu, chặn câu đã dùng trên đủ 8 bảng, nhóm đã dùng, hoàn tác khôi phục và xóa, giữ bản nhập khi đã có học viên làm, lịch sử |
| `ImportPackageMediaTest` | Audio nhóm, ảnh lựa chọn, ảnh câu: sai dạng, không có, chưa READY, sai loại, thiếu mô tả, cỡ và vị trí sai; mã YouTube ở cột Video |
| `MediaLibraryApiTest` | Thư viện: chỉ READY, mới nhất trước, lọc loại, tìm theo tên (escape `%` `_`) và mã, cursor, tham số sai, 401/403, lưu tên file gốc; link ngoài: YouTube, ảnh đổi WebP, audio, nội dung giả mạo MIME, ảnh hỏng, chặn IP nội bộ, metadata và chuyển hướng |
| `ExternalFetcherTest`, `AddressGuardTest` | Tải link: chuyển hướng, quá số lần, DNS trả IP nội bộ hoặc lẫn, DNS rebinding, quá cỡ (Content-Length, chunked), máy chủ im lặng, nhỏ giọt quá tổng thời gian, 404, tên miền không có, chính sách https/443; bảng IP bị chặn và được phép |
| `ImportPackageSecurityTest`, `ConfirmBodyConverterTest` | File và thân bước xác nhận quá cỡ (kể cả chunked), lồng sâu, chuỗi dài, số dài ở cả hai bước, gói sâu đúng 40 tầng qua được cả hai bước, JSON hỏng, trường lạ, giới hạn số mục, nguồn sai, phân quyền 401/403, cách ly giữa các bộ, bộ không có |
| `ImportMediaFilesTest` | Tên file media thành mã, đề đầu vào: kỹ năng, nhóm dùng chung, xuất rồi nhập lại |
| `ExcelPackageTest` | File mẫu xem trước sạch, liên kết P1/G1, nhập lại là Bỏ qua; sheet viết tay: lỗi từng dòng, ảnh lựa chọn, media câu, thẻ, cột JSON; gói giả trỏ nhóm bộ khác bị chặn |
| `BankExportTest` | Xuất rồi nhập lại toàn Bỏ qua, sửa một ô thì Cập nhật; gán và giữ `Q{id}`/`P{id}`/`G{id}`, trùng khóa; bỏ câu lưu trữ và SPEAKING_REFLEX; 401/403/404/400; audit `EXPORT_BANK` |
| `QuestionUsageCoverageTest`, `CmsDeleteBranchTest` | Điều kiện "đã dùng" đủ bảng; chấm lại không có lượt làm vẫn chặn xóa nhánh |

## 10. Chưa làm

Chạy nền cho bộ lớn, chế độ Thay thế, xuất JSON.
