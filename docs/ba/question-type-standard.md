# Đề xuất chuẩn hóa dạng câu hỏi

Đã chốt 2026-12-09 (D-202): chủ dự án đồng ý theo phương án đề xuất. Chưa code phần nào.

Nguồn đã rà:
- `D:\pps-education`: `QuestionImportService`, `Question`, `ExerciseAttemptService`, `QuestionEditorForm`, `TakeExerciseModal`, `docs/tong-hop-dang-bai-theo-ky-nang.md`.
- Dự án này: `QuestionType.java` (43 kiểu), `exercise/validation`, `exercise/grading`, `LayoutValidator`, `question-type-mapping.md` (39 dạng Figma).

---

## 1. Hiện trạng

### 1.1 pps-education

- **Ba bộ tên cho cùng một thứ.** Có 8 kiểu trong DB, 21 mã Excel và 19 kiểu giao diện. Ví dụ một dạng mang 4 tên: `NGHE_NHIEU_DAP_AN`, `NHIEU_DAP_AN`, `MULTIPLE_ANSWER`, `LISTENING_MULTIPLE_ANSWER`.
- **Dạng hiển thị được đoán từ thuộc tính phụ:**
  - câu có ảnh;
  - kỹ năng Nghe;
  - đúng 2 lựa chọn;
  - `format="form"`.
  
  Hệ quả: đổi ảnh hay đổi kỹ năng là đổi luôn dạng câu.
- **Một kiểu gánh nhiều dạng khác hẳn.** `MULTIPLE_CHOICE` dùng cho trắc nghiệm thường, lưới A–D, đọc điền từ, trắc nghiệm ảnh và nghe chọn hình.
- **Dấu phân cách đa nghĩa.** Dấu `|` mang 7 nghĩa tùy mã (giữa chỗ trống, giữa câu, giữa ảnh, giữa đáp án…). Dấu `/` là đáp án thay thế.
- **Chấm không nhất quán.** Điền từ có hộp từ phải đúng hết mới có điểm; điền từ theo nhóm thì chấm từng câu.
- **Mã lạ không báo lỗi.** Mã không khớp bị gán im lặng thành câu Nói.

### 1.2 Dự án này (43 kiểu)

Đã tốt hơn pps-education (một tên cho mỗi kiểu, có nhóm câu và bố cục) nhưng vẫn còn:
- **Kiểu tách theo chủ đề chứ không theo cách trả lời.** Có `CONNECTIVE_MCQ` và `MCQ`, có `CONNECTIVE_REWRITE` và `GRAMMAR_REWRITE`.
- **17 kiểu IELTS chỉ khác tên và tên trường.** Luật chấm giống nhau. Ví dụ đáp án lúc là `accepted`, lúc `value`, `option` hay `word`; đề lúc là `slot`, `statement`, `paragraph`, `stem` hay `label`.
- **Bốn cách so chữ khác nhau.** `FILL_TEXT` gộp khoảng trắng, `CONNECTIVE_CLOZE` thì không, `DICTATION` bỏ dấu câu, phần viết lại bỏ dấu cuối.
- **Điểm lẻ không thống nhất.** Có ở `WORD_BANK`, `MATCH_OPTIONS`, `CHOICE_MULTI`, `GRAMMAR_IDENTIFY`. Không có ở `CONNECTIVE_CLOZE`, `CONNECTIVE_MATCH`, `VIDEO_CONNECTIVE` (dù dùng chung phép so với `CHOICE_MULTI`).
- **Lỗi sẵn có:**
  - `GRAMMAR_REWRITE` có trường `requiredElement` nhưng lúc chấm không kiểm.
  - `LETTER_ORDER`: phần kiểm tra lúc soạn cho tối đa 30 chữ, phần chấm cho tối đa 100.
  - Bố cục `OPTIONS` và `MAP` cùng tên trường `options` nhưng khác hình dạng.

---

## 2. Nguyên tắc

1. **Kiểu câu theo cách học viên trả lời**, không theo chủ đề, không theo kỳ thi.
2. **Ngữ cảnh nằm ở nhóm câu** (`question_groups`, D-182): đoạn đọc, audio, video, ảnh, bố cục (đoạn văn có ô trống, bảng, phiếu, lưới…).
3. **Ảnh là nội dung, không đổi kiểu.** Ảnh của câu dùng `question_media`; ảnh của lựa chọn dùng D-196.
4. **Biến thể (`variant`) chỉ đổi nhãn, hướng dẫn và vài trường phụ.** Biến thể không đổi cấu trúc đáp án; không đổi luật chấm, trừ `DICTATION` (bỏ dấu câu khi so chữ). Ví dụ TFNG là biến thể của Đúng/Sai; Cue card là biến thể của Nói.
5. **Một luật so chữ chung** và **một luật điểm lẻ chung** cho mọi kiểu tự chấm (mục 4).
6. **Chủ đề là thẻ, không phải kiểu.** "Từ nối" và "ngữ pháp" chuyển thành thẻ chủ đề của câu, dùng để lọc trong CMS và thống kê.
7. **Một tên dùng chung** cho DB, API, CMS, file nhập (D-195) và nhãn tiếng Việt cho học viên (D-193). File nhập có kiểu hoặc biến thể không biết thì báo lỗi theo dòng, không gán thay.

---

## 3. Bộ kiểu chuẩn: 12 kiểu

| # | Kiểu | Học viên làm gì | Chấm | Gộp từ |
|---|---|---|---|---|
| 1 | `CHOICE_ONE` | Chọn 1 lựa chọn (chữ hoặc ảnh) | Tự chấm | MCQ, CONNECTIVE_MCQ, VIDEO_CONNECTIVE (một đáp án) |
| 2 | `CHOICE_MANY` | Chọn nhiều lựa chọn | Tự chấm, điểm lẻ | CHOICE_MULTI, VIDEO_CONNECTIVE (nhiều đáp án) |
| 3 | `TRUE_FALSE` | Bấm Đúng/Sai (hoặc 3 giá trị) | Tự chấm | TRUE_FALSE, IELTS_TFNG, IELTS_YNNG |
| 4 | `PICK_IN_TEXT` | Bấm chọn từ hoặc cụm từ ngay trong câu | Tự chấm, điểm lẻ | GRAMMAR_IDENTIFY |
| 5 | `GAP_FILL` | Điền chỗ trống: gõ chữ, chọn trong danh sách riêng của chỗ trống, hoặc chọn từ hộp từ | Tự chấm, điểm lẻ theo chỗ | FILL_TEXT, WORD_BANK, CONNECTIVE_CLOZE, DICTATION, LISTEN_FORM, IELTS_SENTENCE, IELTS_SUMMARY, IELTS_SUMMARY_BANK, IELTS_NOTE, IELTS_TABLE, IELTS_FLOWCHART, IELTS_FORM, IELTS_DIAGRAM, IELTS_SHORT |
| 6 | `MATCH` | Ghép mỗi mục với một lựa chọn trong danh sách chung | Tự chấm, điểm lẻ theo mục | MATCH_OPTIONS, CONNECTIVE_MATCH, IELTS_MATCH_INFO, IELTS_MATCH_HEADINGS, IELTS_MATCH_FEATURES, IELTS_MATCH_ENDINGS, IELTS_MATCHING, IELTS_MAP |
| 7 | `ORDER` | Kéo xếp thứ tự các khối (từ thành câu, chữ thành từ) | Tự chấm | GRAMMAR_BUILD, LETTER_ORDER |
| 8 | `FIX_ERROR` | Bấm chỗ sai rồi gõ chữ sửa | Tự chấm | GRAMMAR_SPOT_FIX |
| 9 | `REWRITE` | Viết lại câu theo yêu cầu | Luật trước, Cam chấm sau | CONNECTIVE_REWRITE, GRAMMAR_REWRITE |
| 10 | `WRITING` | Viết đoạn hoặc bài | Cam chấm | WRITING |
| 11 | `SPEAKING` | Ghi âm câu trả lời (có thể sau khi nghe audio hoặc xem video) | Cam/engine chấm | SPEAKING, LISTEN_RECORD, VIDEO_SHORT, VIDEO_CUE, VIDEO_DISCUSS, VIDEO_PICTURE |
| 12 | `SPEAKING_REFLEX` | Phản xạ nói theo bộ (D-197) | Engine + Cam, chấm cả bộ (D-198) | SPEAKING_REFLEX |

Vì sao `SPEAKING_REFLEX` vẫn tách riêng: nó chấm cả bộ một lần qua luồng khác (D-198), không chấm từng câu như `SPEAKING`.

**Bổ sung 2026-12-19 (D-240): kiểu thứ 13 `PRONOUNCE_WORD`.**

| # | Kiểu | Học viên làm gì | Chấm | Gộp từ |
|---|---|---|---|---|
| 13 | `PRONOUNCE_WORD` | Bấm micro đọc to một từ (hoặc cụm ngắn) | Máy khách chấm phát âm trên thiết bị (FR-AI-05), máy chủ quyết đúng/sai theo ngưỡng | mới |

Vì sao là kiểu riêng chứ không là biến thể của `SPEAKING`: nguyên tắc 4 chỉ cho biến thể đổi nhãn, không đổi cấu trúc đáp án và luật chấm. Câu này có đáp án khác hẳn (điểm cả từ và từng âm thay cho bản ghi), chấm khác hẳn (trên máy học viên, không qua Cam, không trừ lượt) và tự chấm được như câu chọn đáp án.

---

## 4. Luật chung cho mọi kiểu tự chấm

### 4.1 So chữ (`TextMatch`)

Áp dụng cho chữ học viên gõ ở `GAP_FILL`, `FIX_ERROR`, `REWRITE`, và đáp án chấp nhận khi soạn. Trước khi so, cả hai phía được chuẩn hóa như sau:
1. Bỏ khoảng trắng đầu và cuối; gộp nhiều khoảng trắng thành một.
2. Không phân biệt hoa thường.
3. Đổi nháy cong `’ ‘ “ ”` thành nháy thẳng.
4. Bỏ dấu câu ở cuối (`. , ! ? ; :`).
5. Biến thể `DICTATION` bỏ thêm mọi dấu câu ở giữa.
6. Không bỏ dấu tiếng Việt hay dấu của chữ nước ngoài.
7. Chuỗi chỉ gồm dấu câu (vd sửa "," thành ";") thì giữ nguyên dấu, không thành rỗng; trừ biến thể `DICTATION`.

Mỗi chỗ có danh sách đáp án chấp nhận `accepted` (≥ 1). Có thể giới hạn số từ `maxWords` (IELTS: "NO MORE THAN TWO WORDS").

Mã lựa chọn (`id`) so nguyên văn, không chuẩn hóa. PR 1 chưa đổi cách so mã của chọn giá trị, hộp từ, sắp xếp chữ cái (vẫn bỏ khoảng trắng đầu cuối, không phân biệt hoa thường); PR 4 đưa về như trên.

### 4.2 Điểm lẻ (`scoring`)

Áp dụng cho `CHOICE_MANY`, `PICK_IN_TEXT`, `GAP_FILL` nhiều chỗ, `MATCH` nhiều mục. Có hai giá trị:
- **`PARTIAL` (mặc định):** điểm = số phần đúng ÷ max(số phần của đáp án, số phần học viên đã trả lời). Trả lời thừa bị trừ.
- **`ALL`:** đúng hết mới có điểm. Người soạn chọn khi cần.

Các kiểu còn lại (`CHOICE_ONE`, `TRUE_FALSE`, `ORDER`, `FIX_ERROR`) chỉ đúng hoặc sai.

### 4.3 Trường chung của mọi câu

Các trường này đã có, giữ nguyên:
- `prompt_html`: đề câu, có thể chứa ảnh.
- `instruction`: hướng dẫn riêng của câu.
- `explanation`: giải thích sau khi nộp.
- `skill`: kỹ năng của câu.
- `sort_order`: thứ tự trong nhóm.
- `question_media`: ảnh của câu (đề ảnh 10.12, 10.13).

Hai trường mới:
- `variant`: mã biến thể, null nếu kiểu không có biến thể.
- `topic_tags`: thẻ chủ đề, ví dụ `CONNECTIVE`, `GRAMMAR`. Danh sách thẻ do người soạn quản lý.

---

## 5. Chi tiết từng kiểu

Ký hiệu trong mục này:
- `payload`: dữ liệu đề, gửi cho học viên.
- `key`: đáp án, không gửi trước khi nộp.
- `answer`: câu trả lời học viên gửi lên.

### 5.1 `CHOICE_ONE`: chọn một đáp án

- **Lựa chọn:** bảng `question_choices` (đã có). Mỗi lựa chọn có:
  - `label`: A, B, C…;
  - nội dung chữ, có thể có 1 ảnh kèm alt (D-196);
  - `is_correct`;
  - giải thích riêng.
- **Ràng buộc:** từ 2 đến 10 lựa chọn, đúng 1 lựa chọn đúng.
- **`payload`:** `{ "shuffle": true }`, tùy chọn: xáo thứ tự lựa chọn.
- **`answer`:** `{ "choiceId": 123 }`
- **Biến thể:** không có. Trắc nghiệm ảnh (10.12) dùng ảnh câu; nghe chọn hình (10.19) dùng ảnh lựa chọn; trắc nghiệm sau video (10.32) đặt trong nhóm có video.
- **CMS:** ô đề, danh sách lựa chọn, đánh dấu đáp án đúng, giải thích từng lựa chọn.

### 5.2 `CHOICE_MANY`: chọn nhiều đáp án

Giống `CHOICE_ONE`, khác ở:
- **Ràng buộc:** ≥ 1 lựa chọn đúng và ≥ 1 lựa chọn sai.
- **`payload`:** `{ "scoring": "PARTIAL" | "ALL", "pick": 2 }`. `pick` là tùy chọn, để hiện "Chọn 2 đáp án" như IELTS.
- **`answer`:** `{ "choiceIds": [1, 3] }`

### 5.3 `TRUE_FALSE`: Đúng/Sai

- **Biến thể:**

  | Biến thể | Giá trị | Ghi chú |
  |---|---|---|
  | `TF` | TRUE, FALSE | mặc định |
  | `TFNG` | TRUE, FALSE, NOT_GIVEN | IELTS Reading |
  | `YNNG` | YES, NO, NOT_GIVEN | IELTS Reading |

- **`payload`:** `{ "statement": "..." }`, tùy chọn. Nếu trống thì dùng đề câu.
- **`key`:** `{ "value": "NOT_GIVEN" }`
- **`answer`:** `{ "value": "TRUE" }`

### 5.4 `PICK_IN_TEXT`: chọn từ trong câu (10.02)

- **`payload`:**
  ```json
  { "tokens": ["She","has","been","living","here","since","2010","."],
    "select": "WORD" | "PHRASE", "scoring": "PARTIAL" }
  ```
  `PHRASE` cho kéo chọn nhiều từ liền nhau.
- **`key`:** `{ "spans": [{ "start": 1, "end": 3, "element": "PRESENT_PERFECT_CONTINUOUS" }] }`. `element` là tùy chọn: có thì học viên phải gọi tên được cấu trúc (như `GRAMMAR_IDENTIFY` hiện nay), không có thì chỉ cần chọn đúng chỗ.
- **`answer`:** `{ "spans": [{ "start": 1, "end": 3, "element": "..." }] }`
- **CMS:** gõ câu, máy tự tách từ, người soạn bôi chọn đoạn đúng và (tùy chọn) gắn tên cấu trúc.

### 5.5 `GAP_FILL`: điền chỗ trống

Đây là kiểu lớn nhất. Có **hai cách đặt chỗ trống**:

**Cách A: chỗ trống nằm trong câu.** Dùng cho một câu hoặc một đoạn ngắn có 1 hay nhiều chỗ trống; cả câu tính là 1 câu hỏi, chấm điểm lẻ theo chỗ.

```json
payload: {
  "text": "I {1} to school every day, but yesterday I {2} by bus.",
  "gaps": [
    { "id": "1", "mode": "TYPE", "maxWords": 1 },
    { "id": "2", "mode": "SELECT", "options": [{"id":"a","text":"go"},{"id":"b","text":"went"}] }
  ],
  "bank": null,
  "scoring": "PARTIAL"
}
key:    { "gaps": { "1": { "accepted": ["go","walk"] }, "2": { "option": "b" } } }
answer: { "gaps": { "1": "go", "2": "b" } }
```

- `mode` của mỗi chỗ:
  - `TYPE`: gõ chữ;
  - `SELECT`: chọn từ danh sách riêng của chỗ đó (như đọc điền từ A–D);
  - `BANK`: chọn từ hộp từ chung `bank`.
- `bank`: `{ "words": [{"id","text"}], "reuse": false }`. `reuse` cho phép dùng một từ nhiều lần.
- Câu chỉ có 1 chỗ và không có `text` thì chỗ trống nằm ngay sau đề (như `FILL_TEXT`, `IELTS_SHORT` hiện nay).

**Cách B: chỗ trống nằm trong bố cục của nhóm.** Dùng cho đoạn văn, ghi chú, bảng, sơ đồ khối, phiếu, sơ đồ có điểm. Mỗi chỗ trống là **1 câu hỏi có số thứ tự riêng**, như IELTS và Cambridge.

```json
payload: { "slot": "s3", "mode": "TYPE" | "SELECT" | "BANK", "options": [...], "maxWords": 2 }
key:     { "accepted": ["library"] }   hoặc   { "option": "b" }
answer:  { "value": "library" }        hoặc   { "value": "b" }
```

Chữ quanh chỗ trống nằm trong bố cục của nhóm (mục 6). Với `mode: BANK`, hộp từ nằm ở bố cục `TEXT` của nhóm.

**Biến thể** (chỉ đổi nhãn và hướng dẫn, riêng `DICTATION` đổi cả luật so chữ):

| Biến thể | Nhãn | Ghi chú |
|---|---|---|
| (trống) | Điền từ | mặc định |
| `DICTATION` | Chép chính tả | nhóm phải có audio; bỏ mọi dấu câu khi so |
| `SENTENCE` | Sentence completion | IELTS |
| `SUMMARY` | Summary completion | IELTS, bố cục TEXT |
| `NOTE` | Note completion | IELTS, bố cục NOTE |
| `TABLE` | Table completion | IELTS, bố cục TABLE |
| `FLOWCHART` | Flow-chart completion | IELTS, bố cục FLOW |
| `FORM` | Form completion | IELTS/Nghe điền phiếu, bố cục FORM |
| `DIAGRAM` | Diagram label completion | IELTS, bố cục DIAGRAM |
| `SHORT` | Short-answer questions | IELTS |

**CMS:**
- Cách A: gõ câu, chèn chỗ trống bằng nút "Thêm chỗ trống" (máy đánh số), rồi chọn kiểu của từng chỗ và nhập đáp án.
- Cách B: soạn bố cục ở nhóm, rồi mỗi chỗ trống tự sinh một câu để nhập đáp án.

### 5.6 `MATCH`: ghép với danh sách chung

Cũng có hai cách:

**Cách A: danh sách trong câu** (ghép hai vế 10.36). Cả câu là 1 câu hỏi.
```json
payload: { "items": [{"id":"1","text":"I was tired,"}],
           "options": [{"id":"A","text":"so I went to bed early."}],
           "reuse": false, "scoring": "PARTIAL" }
key:    { "matches": { "1": "A" } }
answer: { "matches": { "1": "A" } }
```

**Cách B: danh sách ở bố cục nhóm** (IELTS matching, đọc hiểu A–J 10.15, lưới A–D 10.14, gắn nhãn bản đồ). Mỗi mục là 1 câu hỏi.
```json
payload: { "item": "Paragraph C" }
key:     { "option": "F" }
answer:  { "value": "F" }
```

- Danh sách lựa chọn nằm ở bố cục `OPTIONS` (chữ) hoặc `MAP` (điểm trên ảnh) của nhóm.
- Bố cục `OPTIONS` có thêm `display`:
  - `LIST`: danh sách bên cạnh, học viên chọn trong ô thả xuống;
  - `GRID`: bảng câu × chữ cái để bấm ô, dùng cho 10.14 khi có ≤ 5 lựa chọn.
- **Biến thể:** `MATCH_INFO`, `MATCH_HEADINGS`, `MATCH_FEATURES`, `MATCH_ENDINGS`, `MATCHING` (Nghe), `MAP`. Chỉ đổi nhãn IELTS.

### 5.7 `ORDER`: sắp xếp

- **`payload`:**
  ```json
  { "units": [{"id":"u1","text":"been"},{"id":"u2","text":"has"}], "join": "SPACE" | "NONE" }
  ```
  `join`: `SPACE` để xếp từ thành câu (10.10), `NONE` để xếp chữ cái thành từ (10.11).
- **`key`:** `{ "accepted": ["She has been living here"] }`
- **`answer`:** `{ "order": ["u2","u1"] }`
- **Chấm:** ghép chữ của các khối theo thứ tự học viên xếp rồi so với `accepted` bằng `TextMatch`. Cách này hơn cách so mã khối hiện nay ở hai điểm:
  - hai khối cùng chữ đổi chỗ cho nhau vẫn đúng;
  - chấp nhận được nhiều thứ tự đúng.
- **Giới hạn:** 2–30 khối, áp dụng cả lúc soạn và lúc chấm.

### 5.8 `FIX_ERROR`: tìm và sửa lỗi (10.38)

- **`payload`:** `{ "tokens": [...] }`
- **`key`:** `{ "position": 4, "corrections": ["went"] }`
- **`answer`:** `{ "position": 4, "correction": "went" }`
- **Chấm:** đúng khi bấm đúng vị trí và chữ sửa khớp một trong `corrections`.

### 5.9 `REWRITE`: viết lại câu

- **`payload`:**
  ```json
  { "sentence": "...", "requiredWord": "although", "requiredElement": "PASSIVE_VOICE" }
  ```
  `requiredWord` và `requiredElement` đều tùy chọn.
- **`key`:** `{ "accepted": ["..."] }`, có thể rỗng.
- **`answer`:** `{ "text": "..." }`, tối đa 1000 ký tự.
- **Chấm:**
  1. Câu rỗng hoặc thiếu `requiredWord` thì sai.
  2. Khớp `accepted` thì đúng.
  3. Còn lại Cam chấm. Cam chấm cả `requiredElement`, sửa lỗi hiện nay là trường này bị bỏ qua.
- **Biến thể:** không có. "Viết lại với từ nối" dùng thẻ chủ đề `CONNECTIVE`.

### 5.10 `WRITING`: viết tự luận

Giữ nguyên: `{ "task": "...", "requiredWords": 150, "ieltsTask": "TASK1" | "TASK2" }`. Band theo D-199.

### 5.11 `SPEAKING`: nói

**Biến thể:**

| Biến thể | Nhóm cần có | Trường riêng | Figma |
|---|---|---|---|
| (trống) | — | `part` 1–3, `cueCard` (part 2) | 10.27, 10.35 |
| `AFTER_AUDIO` | audio | — | 10.23 |
| `VIDEO_SHORT` | video | `at` (giây) | 10.28 |
| `VIDEO_CUE` | video | `at`, `cue` | 10.29 |
| `VIDEO_DISCUSS` | video | `at`, `instruction` | 10.30 |
| `VIDEO_PICTURE` | video | `at`, ảnh câu | 10.31 |

- **Trường chung:** `prompt` (≤ 2000 ký tự), `maxSeconds` (10–180).
- **Chấm:** như hiện nay (Cam/engine qua phiên chấm).

### 5.12 `SPEAKING_REFLEX`

Giữ nguyên (D-197, D-198).

### 5.13 `PRONOUNCE_WORD`: đọc to từ (D-240)

- **`payload`:** `{ "word": "comfortable", "phones": "K AH M F ER T AH B AH L" }`. `word` tối đa 100 ký tự, có ít nhất một chữ cái. `phones` là chuỗi âm ARPAbet không dấu nhấn (39 âm của mô hình D-236), gửi cho học viên để máy khách chấm. Người soạn để trống thì máy chủ tra CMUdict theo `word` (như giải nghĩa từ, D-237); đổi `word` trong CMS thì chuỗi âm cũ bị bỏ để tra lại. Từ không có trong CMUdict thì người soạn phải nhập. `stressedPhones` (D-241): bản còn số dấu nhấn CMUdict, từ cách nhau " | ", máy chủ tự điền để web hiện IPA (/ˈkʌmfɚtəbəl/); không có thì IPA không dấu nhấn.
- **`key`:** không có.
- **`answer`:** `{ "score": 82, "phones": [{ "phone": "K", "score": 95, "heardAs": null }, { "phone": "AE", "score": 54, "heardAs": "EH" }] }`, điểm nguyên 0–100.
- **Chấm:** đúng khi `score` ≥ `app.pronunciation.pass-score` (chủ dự án chọn 80) và kết quả khớp câu: đủ và đúng thứ tự âm của `phones`, `heardAs` thuộc bộ 39 âm, `score` lệch trung bình điểm từng âm không quá 1. Sau khi nộp, "đáp án đúng" là `{ "phones": "..." }`. Không chấm lại khi sửa câu: điểm cũ gắn với chuỗi âm lúc học viên đọc.
- **Phạm vi:** chỉ ở bộ luyện tập. Bộ chế độ thi và đề đầu vào không nhận câu này, và bộ có câu này không chuyển sang chế độ thi được.
- **Biến thể:** không có. **Họ thống kê:** Từ vựng.

---

## 6. Bố cục nhóm (`question_groups.layout`)

Phần ngữ cảnh của nhóm giữ nguyên: tiêu đề, hướng dẫn, đoạn đọc (`passage_html`), audio, giới hạn số lần nghe, lời thoại, video (tải lên hoặc YouTube).

| Bố cục | Trường | Dùng cho | Thay đổi so với hiện tại |
|---|---|---|---|
| (không có) | — | Danh sách câu thường | — |
| `TEXT` | `html` có `{slot}`, `bank?: {words, reuse}` | Đoạn văn có chỗ trống: 10.09, 10.16, IELTS summary | Gộp `TEXT_BANK` vào bằng trường `bank` |
| `NOTE` | `lines[].html` có `{slot}` | IELTS note | — |
| `TABLE` | `header[]`, `rows[][]` có `{slot}` | IELTS table | — |
| `FLOW` | `steps[]` có `{slot}` | IELTS flow-chart | — |
| `FORM` | `rows[]: {label, slot}` hoặc `{label, value}` | Nghe điền phiếu 10.22, IELTS form | — |
| `DIAGRAM` | ảnh, `points[]: {slot, x, y}` | IELTS diagram | — |
| `OPTIONS` | `options[]: {id, text}`, `reuse`, `display: LIST \| GRID` | IELTS matching, 10.14, 10.15 | Thêm `display` |
| `MAP` | ảnh, `points[]: {id, x?, y?}` (bỏ cả `x`, `y` khi chữ cái đã in sẵn trên ảnh, D-218) | IELTS map | Đổi tên `options` thành `points` cho khỏi trùng với `OPTIONS` |

**Ràng buộc chéo** (đã có, giữ nguyên):
- mỗi `{slot}` có đúng một câu;
- câu Cách B phải trỏ tới slot hoặc mã lựa chọn có thật trong bố cục;
- câu `DICTATION` và `SPEAKING AFTER_AUDIO` cần nhóm có audio;
- câu video cần nhóm có video.

**Nghe ép (10.25):** là cờ của bộ câu, không thuộc kiểu hay bố cục.

---

## 7. Bảng đầy đủ: dạng → kiểu chuẩn

### 7.1 39 dạng Figma

| Mã | Dạng | Kiểu | Biến thể | Nhóm / bố cục | Nguồn pps-education |
|---|---|---|---|---|---|
| 10.01 | Chọn một đáp án | CHOICE_ONE | | | TRAC_NGHIEM |
| 10.02 | Chọn từ trong câu | PICK_IN_TEXT | | | INLINE_CHOICE (ngầm) |
| 10.03 | Chọn nhiều đáp án | CHOICE_MANY | | | MULTIPLE_ANSWER |
| 10.04 | Đúng/Sai | TRUE_FALSE | TF | | TRUE_FALSE |
| 10.05 | Điền từ | GAP_FILL (A, TYPE) | | | DIEN_TU |
| 10.06 | Điền từ theo nhóm | GAP_FILL (A, TYPE) × nhiều câu | | Nhóm, hộp từ tham khảo ở hướng dẫn nhóm | DIEN_TU_NHOM |
| 10.07 | Điền từ theo hình | GAP_FILL + ảnh câu | | | ANH_DIEN_TU |
| 10.08 | Chọn từ trong hộp | GAP_FILL (A, BANK) | | | DIEN_TU_HOP_TU_VUNG |
| 10.09 | Điền vào đoạn văn | GAP_FILL (B, TYPE hoặc SELECT) | | TEXT | DIEN_TU_DOAN_VAN |
| 10.10 | Sắp xếp câu | ORDER (SPACE) | | | SAP_XEP_CAU |
| 10.11 | Sắp xếp chữ cái | ORDER (NONE) | | | SAP_XEP_CHU_CAI |
| 10.12 | Đề ảnh · Trắc nghiệm | CHOICE_ONE + ảnh câu | | | ANH_TRAC_NGHIEM |
| 10.13 | Đề ảnh · Điền từ | GAP_FILL + ảnh câu | | | ANH_DIEN_TU |
| 10.14 | Đọc hiểu · Lưới A–D | MATCH (B) | | Đoạn đọc + OPTIONS `GRID` | DOC_HIEU_LUOI |
| 10.15 | Đọc hiểu · Đáp án chung A–J | MATCH (B) | | Đoạn đọc + OPTIONS `LIST` | DOC_HIEU_NOI_DAP_AN |
| 10.16 | Đọc điền từ | GAP_FILL (B, SELECT) | | TEXT | DOC_DIEN_TU |
| 10.17 | Đọc · Nhóm câu độc lập | bất kỳ | | Đoạn đọc | nhiều câu chung đoạn |
| 10.18 | Nghe · Chọn đáp án chữ | CHOICE_ONE | | Audio | TRAC_NGHIEM_VOICE |
| 10.19 | Nghe · Chọn hình | CHOICE_ONE, lựa chọn có ảnh | | Audio | NGHE_CHON_HINH |
| 10.20 | Nghe · Chọn nhiều đáp án | CHOICE_MANY | | Audio | NGHE_NHIEU_DAP_AN |
| 10.21 | Nghe · Điền từ | GAP_FILL | | Audio | NGHE_DIEN_TU |
| 10.22 | Nghe · Điền phiếu | GAP_FILL (B) | FORM | Audio + FORM | NGHE_PHIEU_THONG_TIN |
| 10.23 | Nghe · Nộp audio | SPEAKING | AFTER_AUDIO | Audio | NGHE_NOP_AUDIO |
| 10.24 | Nghe · Nhóm câu | bất kỳ | | Audio | nhiều câu chung audio |
| 10.25 | Nghe ép | — | | Cờ của bộ | Nghe ép (V226) |
| 10.26 | Viết tự luận | WRITING | | | TU_LUAN |
| 10.27 | Nói · Tải bản ghi | SPEAKING | | | SPEAKING |
| 10.28 | Video phản xạ · Câu ngắn | SPEAKING | VIDEO_SHORT | Video | REFLEX SHORT |
| 10.29 | Video phản xạ · Cue card | SPEAKING | VIDEO_CUE | Video | REFLEX PART2 |
| 10.30 | Video phản xạ · Thảo luận | SPEAKING | VIDEO_DISCUSS | Video | REFLEX PET4 |
| 10.31 | Video phản xạ · Tả tranh | SPEAKING | VIDEO_PICTURE | Video | REFLEX PICTURE |
| 10.32 | Video từ kết nối | CHOICE_ONE / CHOICE_MANY | | Video | CONNECTION |
| 10.33 | Luyện nghe | bất kỳ | | Audio | UC-26 mode LISTENING |
| 10.34 | Chép chính tả | GAP_FILL | DICTATION | Audio | UC-26 mode DICTATION |
| 10.35 | Luyện nói | SPEAKING | | | UC-26 mode SPEAKING |
| 10.36 | Ghép hai vế | MATCH (A) | | | không có |
| 10.37 | Viết lại với từ nối | REWRITE + thẻ CONNECTIVE | | | không có |
| 10.38 | Tìm và sửa lỗi | FIX_ERROR | | | không có |
| 10.39 | Lô bài tập | — | | Bộ gộp nhiều dạng | Lô BTVN |

**Các mã Figma trùng nhau:** 10.07 với 10.13, 10.24 với 10.33, 10.27 với 10.35. Mỗi cặp là cùng một kiểu và cùng một nhóm, chỉ khác tên trên menu.

### 7.2 17 dạng IELTS

| Dạng IELTS | Kiểu | Biến thể | Bố cục |
|---|---|---|---|
| True / False / Not Given | TRUE_FALSE | TFNG | |
| Yes / No / Not Given | TRUE_FALSE | YNNG | |
| Matching information | MATCH (B) | MATCH_INFO | OPTIONS |
| Matching headings | MATCH (B) | MATCH_HEADINGS | OPTIONS |
| Matching features | MATCH (B) | MATCH_FEATURES | OPTIONS |
| Matching sentence endings | MATCH (B) | MATCH_ENDINGS | OPTIONS |
| Matching (Listening) | MATCH (B) | MATCHING | OPTIONS |
| Plan / Map labelling | MATCH (B) | MAP | MAP |
| Multiple choice (1 đáp án) | CHOICE_ONE | | |
| Multiple choice (nhiều đáp án) | CHOICE_MANY (`pick`) | | |
| Sentence completion | GAP_FILL | SENTENCE | |
| Summary completion (gõ) | GAP_FILL (B, TYPE) | SUMMARY | TEXT |
| Summary completion (hộp từ) | GAP_FILL (B, BANK) | SUMMARY | TEXT + `bank` |
| Note completion | GAP_FILL (B) | NOTE | NOTE |
| Table completion | GAP_FILL (B) | TABLE | TABLE |
| Flow-chart completion | GAP_FILL (B) | FLOWCHART | FLOW |
| Form completion | GAP_FILL (B) | FORM | FORM |
| Diagram label completion | GAP_FILL (B) | DIAGRAM | DIAGRAM |
| Short-answer questions | GAP_FILL | SHORT | |
| Writing Task 1 / 2 | WRITING | | |
| Speaking Part 1 / 2 / 3 | SPEAKING (`part`) | | |

---

## 8. Chuyển dữ liệu: 43 kiểu cũ → 12 kiểu mới

| Kiểu cũ | Kiểu mới + biến thể | Đổi dữ liệu |
|---|---|---|
| MCQ, CONNECTIVE_MCQ | CHOICE_ONE | Giữ lựa chọn. CONNECTIVE_MCQ thêm thẻ CONNECTIVE |
| CHOICE_MULTI | CHOICE_MANY | Thiếu `scoring` thì ghi PARTIAL |
| VIDEO_CONNECTIVE | CHOICE_MANY nếu `multiple=true` (scoring ALL để giữ cách chấm cũ); thiếu `multiple` hoặc `false` thì CHOICE_ONE | Thêm thẻ CONNECTIVE |
| TRUE_FALSE | TRUE_FALSE + TF/TFNG/YNNG theo `options` | `answer` → `value` |
| IELTS_TFNG, IELTS_YNNG | TRUE_FALSE + TFNG/YNNG | Giữ `statement`, `value` |
| GRAMMAR_IDENTIFY | PICK_IN_TEXT | `select: PHRASE`, scoring PARTIAL, thẻ GRAMMAR |
| FILL_TEXT | GAP_FILL (A, 1 chỗ, không `text`) | `accepted` → `gaps.1.accepted` |
| DICTATION | GAP_FILL + DICTATION | như FILL_TEXT |
| CONNECTIVE_CLOZE | GAP_FILL (A, TYPE) | `{id}` giữ nguyên; `blanks` → `gaps`; scoring ALL để giữ cách chấm cũ; thẻ CONNECTIVE |
| WORD_BANK | GAP_FILL (A, BANK) | `words` → `bank.words` (thêm id); đáp án chữ → id |
| LISTEN_FORM, IELTS_FORM | GAP_FILL (B) + FORM | `slot` giữ; `accepted` giữ |
| IELTS_SUMMARY/NOTE/TABLE/FLOWCHART/DIAGRAM | GAP_FILL (B) + biến thể tương ứng | như trên |
| IELTS_SUMMARY_BANK | GAP_FILL (B, BANK) + SUMMARY | bố cục TEXT_BANK → TEXT + `bank`; `word` → `option` |
| IELTS_SENTENCE | GAP_FILL (A) + SENTENCE | `before`/`after` → `text` = before + `{1}` + after |
| IELTS_SHORT | GAP_FILL (A) + SHORT | `question` → đề câu |
| MATCH_OPTIONS | MATCH (A) | giữ |
| CONNECTIVE_MATCH | MATCH (A) | `left`/`right` → `items`/`options`; `pairs` → `matches`; scoring ALL; thẻ CONNECTIVE |
| IELTS_MATCH_*, IELTS_MATCHING | MATCH (B) + biến thể | `statement`/`paragraph`/`stem` → `item` |
| IELTS_MAP | MATCH (B) + MAP | bố cục MAP `options` → `points` |
| GRAMMAR_BUILD | ORDER (SPACE) | `blocks` → `units`; `order` → `accepted` = ghép chữ |
| LETTER_ORDER | ORDER (NONE) | `letters.ch` → `units.text`; `word` → `accepted` |
| GRAMMAR_SPOT_FIX | FIX_ERROR | giữ; thẻ GRAMMAR |
| CONNECTIVE_REWRITE, GRAMMAR_REWRITE | REWRITE | `acceptedAnswers` → `accepted`; thẻ tương ứng |
| WRITING | WRITING | giữ |
| SPEAKING | SPEAKING | giữ |
| LISTEN_RECORD | SPEAKING + AFTER_AUDIO | giữ |
| VIDEO_SHORT/CUE/DISCUSS/PICTURE | SPEAKING + biến thể cùng tên | giữ |
| SPEAKING_REFLEX | SPEAKING_REFLEX | giữ |

- **Câu trả lời đã nộp** (`student_answers`) được đổi theo cùng bảng, để màn kết quả cũ vẫn mở được.
- **Kiểu cũ chấm đúng hết** (CONNECTIVE_CLOZE, CONNECTIVE_MATCH, VIDEO_CONNECTIVE) giữ `scoring: ALL`, nên điểm cũ không đổi. Người soạn có thể chuyển sang PARTIAL sau.

---

## 9. Cách làm

**Vì sao nên làm bây giờ:** chưa lên staging, chưa có dữ liệu thật, chỉ có dữ liệu demo. Đổi lúc này rẻ nhất. Sau khi có học viên thật, mọi lượt làm bài đều phải được chuyển đổi và kiểm lại.

Chia theo nhóm kiểu. Mỗi PR làm trọn backend, CMS, màn làm bài, migration của nhóm đó và test:

| PR | Phạm vi |
|---|---|
| 1 | Nền: cột `variant`, `topic_tags`; `TextMatch` và `scoring` chung; sửa 3 lỗi sẵn có ở mục 1.2 |
| 2 | CHOICE_ONE, CHOICE_MANY, TRUE_FALSE |
| 3 | GAP_FILL (cả Cách A và B) + bố cục TEXT gộp bank |
| 4 | MATCH (cả Cách A và B) + OPTIONS `display` + MAP `points` |
| 5 | ORDER, PICK_IN_TEXT, FIX_ERROR, REWRITE |
| 6 | SPEAKING gộp biến thể; bỏ hẳn 43 kiểu cũ khỏi enum và CHECK |
| 7 | Nhập hàng loạt (#18, D-195) theo tên chuẩn |

Trong lúc chuyển, kiểu cũ và kiểu mới cùng tồn tại; PR 6 mới xóa kiểu cũ. Mobile làm sau, dùng thẳng kiểu chuẩn.

Ghi chú tiến độ: PR 1–5 đã bỏ 38 kiểu cũ; PR 6 bỏ 5 kiểu nói còn lại (`LISTEN_RECORD`, `VIDEO_SHORT`, `VIDEO_CUE`, `VIDEO_DISCUSS`, `VIDEO_PICTURE`).

**File nhập (D-195):** đặc tả nhập đang chờ duyệt sẽ sửa theo bản này. Nguyên tắc: mỗi dấu phân cách chỉ một nghĩa; chỗ trống viết `{1}`, `{2}` trong chữ; nhiều đáp án chấp nhận cách nhau bằng `|`; kiểu và biến thể là hai cột riêng.

---

## 10. Dạng đặc thù

Đã rà từng dạng; không dạng nào phá vỡ mô hình "kiểu theo cách trả lời, ngữ cảnh ở nhóm". Những chỗ đặc thù và cách xử lý:

| Dạng | Đặc thù | Xử lý |
|---|---|---|
| Phản xạ nói theo bộ (D-197) | Chấm cả bộ một lần, luồng engine riêng | Giữ kiểu riêng `SPEAKING_REFLEX` |
| Chép chính tả (10.34) | So chữ bỏ mọi dấu câu | Biến thể `DICTATION` của `GAP_FILL`, biến thể duy nhất đổi luật so chữ |
| Video phản xạ (10.28–10.31) | Câu gắn mốc giây trong video của nhóm | Biến thể của `SPEAKING`; trường `at` và ràng buộc mốc giữ như D-158 |
| Gắn nhãn sơ đồ, bản đồ | Chỗ trống hoặc lựa chọn là điểm trên ảnh | Bố cục `DIAGRAM`, `MAP` của nhóm; kiểu vẫn là `GAP_FILL`, `MATCH` |
| Chọn từ trong câu kèm tên cấu trúc | Học viên vừa chọn chỗ vừa gọi tên cấu trúc | Trường `element` tùy chọn trong `PICK_IN_TEXT` |
| Viết lại câu | Cần Cam chấm khi không khớp đáp án mẫu | Kiểu `REWRITE`, chấm luật trước rồi Cam |
| Lưới A–D (10.14) | Chưa chắc các câu dùng chung bộ A–D hay mỗi câu một bộ | Dùng chung: `MATCH` + `OPTIONS` `GRID`. Mỗi câu một bộ: `CHOICE_ONE` trong nhóm, hiện dạng bảng. Kiểm Figma 10.14 khi làm PR 4 |

## 11. Đã chốt (D-202)

1. Nguyên tắc mục 2, gồm "từ nối, ngữ pháp là thẻ chủ đề, không là kiểu".
2. Bộ 12 kiểu (mục 3) và các biến thể (mục 5).
3. Điểm lẻ mặc định `PARTIAL`, người soạn chọn được `ALL`.
4. 10.14: như mục 10.
5. 10.15: học viên bấm chọn, không gõ chữ cái; tối đa 10 lựa chọn (A–J).
6. Đoạn văn có chỗ trống (10.09, 10.16): mỗi chỗ trống là 1 câu có số riêng (Cách B).
7. Gộp các cặp mã Figma trùng: 10.07 với 10.13, 10.24 với 10.33, 10.27 với 10.35.
8. Làm chuẩn hóa trước nhập hàng loạt (#18, D-195), theo 7 PR ở mục 9.
9. (D-240, 2026-12-19) Thêm kiểu `PRONOUNCE_WORD` (mục 3, 5.13).
