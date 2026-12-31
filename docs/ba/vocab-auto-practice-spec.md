# Đặc tả: Tự sinh bài luyện từ bộ thẻ từ

> **Trạng thái:** nháp 2026-12-31, chờ chủ dự án duyệt. **Chưa code.** Duyệt thì ghi thành D-xx và bổ sung PRD/SRS (câu chữ đề xuất ở mục 11).
> **Mã đề xuất:** FR-LMS-08 (mới). Liên quan: FR-LMS-04, FR-LMS-07, FR-RET-01, FR-RET-02, D-172, D-226, D-231, D-257.
> **Quan hệ với `vocab-practice-proposal.md`:** đây là một phần nhỏ, làm được riêng. Lịch ôn ngắt quãng, sổ từ cá nhân, trang `/tu-vung` không nằm trong đặc tả này.

## 1. Mục tiêu và phạm vi

Người soạn nhập thẻ từ một lần. Học viên học thẻ xong thì có ngay bài luyện chính những từ đó, không ai phải soạn thêm câu.

**Lệch tài liệu cần duyệt:** SRS FR-LMS-07 ghi thẻ từ "Không chấm điểm, không trừ lượt". Màn lật thẻ giữ nguyên như vậy. Bài luyện là chức năng mới đứng cạnh, có báo đúng/sai, vẫn không trừ lượt chấm và không gọi AI.

| Trong phạm vi | Ngoài phạm vi |
|---|---|
| 6 dạng câu tự sinh, chấm ngay trên máy chủ | Đọc to từ, đặt câu, kể chuyện (cần mô hình hoặc Cam chấm) |
| Luyện trong một bộ thẻ | Trộn từ của nhiều bộ, nhiều unit |
| Ưu tiên từ chưa thuộc trong bộ | Lịch ôn theo ngày, nhắc ôn |
| CMS: bật/tắt, xem trước, báo thẻ thiếu dữ liệu | Sửa tay từng câu tự sinh |
| Web | Mobile (dùng lại API khi làm app) |

BQ-24 mục (2) (bài tập từ vựng soạn tay lấy từ đâu) vẫn mở; đặc tả này không phụ thuộc và không trả lời thay câu đó.

## 2. Tác nhân và quyền

| Tác nhân | Được làm |
|---|---|
| Học viên | Luyện bộ thẻ mình có quyền học: cùng cổng với thẻ từ (còn hạn hoặc học thử, unit đã mở) |
| Người soạn (Phòng Đào tạo, giáo vụ, giáo viên theo D-231) | Bật/tắt luyện cho bộ, xem trước. Dùng đúng quyền đang sửa được bộ thẻ, không thêm quyền mới |

Máy chủ kiểm quyền ở **mọi** request, và phiên luyện phải thuộc chính học viên; phiên của người khác trả 404.

## 3. Sáu dạng câu

| Mã | Dạng | Học viên làm | Thẻ cần có | Bậc |
|---|---|---|---|---|
| `MEANING_CHOICE` | Chọn nghĩa | Nhìn từ, chọn 1 trong 4 nghĩa | Nghĩa | 1 |
| `IMAGE_CHOICE` | Chọn ảnh | Nhìn từ, chọn 1 trong 4 ảnh | Ảnh; ít nhất 3 thẻ khác cũng có ảnh | 1 |
| `MATCH` | Nối cặp | Nối 4 từ với 4 nghĩa | Nghĩa | 1 |
| `LISTEN_CHOICE` | Nghe chọn từ | Nghe, chọn 1 trong 4 từ | File audio | 2 |
| `SPELL` | Xếp chữ | Nhìn nghĩa, xếp chữ cái thành từ | Một từ đơn, chỉ gồm chữ a–z, 3–12 chữ | 2 |
| `GAP` | Điền từ | Gõ từ vào câu ví dụ bị khuyết | Ví dụ có chứa đúng từ đó | 3 |

**Thẻ thiếu dữ liệu của dạng nào thì chỉ bỏ dạng đó.** Mọi thẻ trong bộ đã xuất bản đều có nghĩa, nên luôn có ít nhất dạng Chọn nghĩa khi bộ đủ điều kiện ở mục 4.1.

### 3.1 Luật riêng từng dạng

- **Chọn ảnh:** mô tả ảnh cho trình đọc màn hình là nghĩa của thẻ tương ứng (thẻ từ hiện chưa có ô mô tả ảnh).
- **Nghe chọn từ:** chỉ dùng file audio của thẻ, không dùng giọng thiết bị, giống nút Nghe của FR-LMS-07. Từ lấy từ giải nghĩa bài giảng chưa có audio nên chưa có dạng này cho tới khi người soạn thêm file.
- **Xếp chữ:** thứ tự xáo phải khác từ gốc; từ chỉ gồm một chữ lặp lại thì bỏ. So không phân biệt hoa thường; hai chữ giống nhau đổi chỗ vẫn đúng.
- **Điền từ:**
  - Tìm từ trong ví dụ theo ranh giới từ, không phân biệt hoa thường; cụm nhiều từ khớp cả cụm. Che mọi chỗ xuất hiện.
  - Không tự đoán dạng biến đổi: thẻ *analyze*, ví dụ dùng *analyzed* thì bỏ dạng này.
  - Hiện kèm nghĩa, chữ cái đầu và số chữ, để từ đồng nghĩa khác không thành một đáp án hợp lý mà bị chấm sai.
  - So chữ bằng `AnswerTextMatcher` đang dùng cho bài học theo bước (bỏ hoa thường, khoảng trắng thừa, dấu câu cuối).

### 3.2 Chọn đáp án nhiễu

1. Lấy từ các thẻ khác trong bộ; thiếu thì lấy thêm từ bộ thẻ **đã xuất bản** khác của cùng Topic.
2. Ưu tiên thẻ cùng từ loại. Với Nghe chọn từ, ưu tiên thêm từ viết gần giống.
3. Loại thẻ gây ra hai đáp án đúng:
   - trùng từ (sau chuẩn hóa);
   - nghĩa trùng nhau, hoặc chung một nghĩa con khi tách theo dấu `,` `;` `/` ("to, lớn" và "lớn");
   - cùng phiên âm (dạng Nghe chọn từ), cùng ảnh (dạng Chọn ảnh).
4. Không đủ 3 đáp án nhiễu thì bỏ dạng đó cho thẻ này.

Luật ở bước 3 chỉ bắt được nghĩa viết giống nhau, không bắt được đồng nghĩa viết khác chữ. Vì vậy có bước xem trước ở CMS (mục 6).

## 4. Tạo phiên luyện

### 4.1 Khi nào có nút Luyện

Đủ cả bốn điều kiện: bộ đã xuất bản; người soạn đã bật luyện; học viên đã lật hết thẻ của bộ (D-257); bộ có ít nhất 4 thẻ khác nghĩa.

### 4.2 Chọn từ

Mỗi phiên lấy tối đa 10 từ, mỗi từ hỏi đúng một lần (chưa kể câu quay lại). Thứ tự ưu tiên:

1. Từ lần luyện gần nhất trả lời sai.
2. Từ chưa luyện; trong đó từ đang đánh dấu "Chưa nhớ" đi trước.
3. Từ có số lần đúng ít nhất, rồi tới từ lâu chưa luyện nhất.

### 4.3 Chọn dạng

| Số lần đúng của từ | Bậc |
|---|---|
| 0 | 1 |
| 1–2 | 2 |
| Từ 3 | 3 |

- Bậc được chọn không có dạng nào dùng được thì lùi xuống bậc thấp hơn gần nhất.
- Trong một bậc, chọn dạng ít xuất hiện nhất trong phiên; tránh hai câu liền nhau cùng dạng nếu còn cách khác.
- Trả lời sai thì số lần đúng của từ giảm 1, không dưới 0.
- Mỗi phiên tối đa một câu Nối cặp, chỉ dùng khi phiên có từ 8 từ trở lên và đủ 4 từ bậc 1, để bộ nhỏ không chỉ còn một màn. Một câu Nối cặp tính là 4 từ.

Ví dụ phiên đầu của bộ 10 từ, có ảnh: 1 câu Nối cặp (4 từ) + 3 câu Chọn nghĩa + 3 câu Chọn ảnh = 7 màn, 10 từ.

### 4.4 Chụp nội dung

Câu hỏi, đáp án và mã media được **chụp vào phiên** lúc tạo. Người soạn sửa hay xóa thẻ sau đó không làm hỏng phiên đang mở; phiên sau mới dùng nội dung mới. Link audio, ảnh ký lại mỗi lần tải phiên.

## 5. Luồng học viên

### 5.1 Luồng chính

1. Học xong thẻ, màn kết thúc có nút **Luyện từ** cạnh nút sang mục kế tiếp. Mở lại bộ đã hoàn thành cũng thấy nút này.
2. Bấm vào: có phiên dở thì làm tiếp, chưa có thì tạo phiên mới. Mỗi màn một câu, có thanh tiến độ và nút Thoát.
3. Trả lời, bấm **Kiểm tra** (dạng chọn một đáp án thì chạm là chấm). Máy chủ chấm và trả kết quả.
4. Đúng: báo đúng. Sai: hiện đáp án đúng kèm nghĩa và ví dụ. Bấm **Tiếp**.
5. Từ trả lời sai quay lại **một lần** ở cuối phiên. Câu thường quay lại nguyên dạng; từ sai trong câu Nối cặp quay lại bằng câu Chọn nghĩa. Lần này sai nữa thì hiện đáp án và đi tiếp.
6. Hết câu, máy chủ tự chốt phiên. Màn kết quả: "8/10 từ", danh sách từ sai kèm nghĩa, XP nếu có, nút **Luyện tiếp** và nút sang mục kế tiếp.

Kết quả chỉ tính **lần trả lời đầu** của mỗi từ. Câu quay lại không đổi điểm và không đổi số lần đúng.

### 5.2 Luồng lỗi và trường hợp biên

| Tình huống | Xử lý |
|---|---|
| Thoát, tải lại, đổi máy | Phiên giữ nguyên, vào lại làm tiếp đúng câu |
| Bấm Luyện từ hai lần, mở hai tab | Chỉ có một phiên mở cho mỗi học viên và bộ thẻ; cả hai nhận cùng phiên |
| Gửi lại câu đã chấm | Trả kết quả đã lưu, không chấm lại, không cộng lần hai |
| Mất mạng khi gửi | Giữ câu trả lời trên màn, hiện "Chưa gửi được" và nút Thử lại |
| Audio hoặc ảnh không tải được | Hiện nút Bỏ qua; từ đó không tính vào kết quả và không đổi số lần đúng |
| Bộ bị gỡ xuất bản hoặc bị tắt luyện giữa phiên | Báo "Bài luyện đang tạm đóng", cho quay về danh sách; phiên giữ lại, bật lại thì làm tiếp |
| Hết hạn khóa, unit bị khóa | Từ chối như màn thẻ từ |
| Bộ đổi thẻ nên không còn đủ 4 thẻ khác nghĩa | Ẩn nút Luyện từ; gọi thẳng API thì báo chưa đủ từ |
| Phiên dở quá 7 ngày | Bỏ phiên cũ, tạo phiên mới; các từ đã trả lời vẫn được ghi nhận |

### 5.3 Tiến độ, XP, chuỗi ngày

- **Không** tính vào điều kiện xong unit hay mở unit sau. Lật hết thẻ vẫn là điều kiện duy nhất của bộ thẻ (D-257).
- Hoàn thành phiên đầu tiên của một bộ: cộng 10 XP, mỗi bộ **một lần**, dùng cơ chế chống cộng trùng sẵn có. Các phiên sau không cộng.
- Mỗi phiên hoàn thành được tính là có học trong ngày (Streak).
- Không vào hồ sơ năng lực, không vào thống kê dạng bài.

## 6. Luồng người soạn (CMS)

Trong hộp thoại bộ thẻ hiện có:

1. Công tắc **Luyện từ**, mặc định tắt. Bật được khi bộ có ít nhất 4 thẻ khác nghĩa.
2. Dòng tóm tắt dữ liệu, ví dụ "20 thẻ · 12 ảnh · 8 audio · 15 ví dụ dùng được". Thẻ có ví dụ không chứa đúng từ thì ghi rõ trên thẻ đó.
3. Nút **Xem trước**: sinh thử một phiên bằng chính bộ luật của học viên, hiện sẵn đáp án, có nút đổi phiên khác. Không lưu gì.

Thấy hai đáp án cùng đúng khi xem trước thì sửa nghĩa trên thẻ cho phân biệt. Bộ đang bật mà sửa thẻ xuống dưới 4 thẻ khác nghĩa thì vẫn lưu được, kèm cảnh báo là học viên tạm thời không thấy nút luyện.

Bật/tắt được ghi nhật ký thao tác như các thay đổi khác của bộ thẻ. Nhân bản phần học (đã sao chép cả bộ thẻ) thì bản sao giữ công tắc này.

## 7. Cấu hình

Đặt ở `app.vocab-practice.*`, chỉnh được, không hỏi lại từng số:

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `words-per-session` | 10 | Số từ mỗi phiên |
| `min-cards` | 4 | Số thẻ khác nghĩa tối thiểu để luyện |
| `match-pairs` | 4 | Số cặp trong câu Nối cặp |
| `match-min-words` | 8 | Phiên có từ bao nhiêu từ mới dùng Nối cặp |
| `level2-after`, `level3-after` | 1, 3 | Số lần đúng để lên bậc |
| `spell-min-length`, `spell-max-length` | 3, 12 | Độ dài từ cho Xếp chữ |
| `open-session-days` | 7 | Hạn của phiên dở |
| `retention-days` | 30 | Giữ phiên đã xong bao lâu rồi xóa |
| `app.retention.xp.vocab-practice` | 10 | XP lần đầu xong một bộ |

Số đáp án của câu chọn cố định là 4.

## 8. Thiết kế kỹ thuật

### 8.1 Dữ liệu (một migration, chỉ thêm)

- `flashcard_sets.practice_enabled boolean NOT NULL DEFAULT false`.
- `vocab_practice_sessions`: `id`, `user_id` (xóa theo tài khoản), `set_id`, `status` (`OPEN`, `DONE`, `EXPIRED`), `questions jsonb` (câu, đáp án, mã media), `answers jsonb`, `correct_words`, `total_words`, `created_at`, `finished_at`. Unique một phần trên `(user_id, set_id)` với phiên `OPEN`; index theo `finished_at` cho việc dọn.
- `vocab_card_stats`: khóa chính `(user_id, card_id)`, `correct_count`, `last_correct`, `last_practiced_at`. Xóa theo thẻ và theo tài khoản.
- `xp_events`: nới ràng buộc `source`, thêm `VOCAB_PRACTICE`; `ref_id` là mã bộ thẻ.

Số lần đúng ở bảng riêng nên dọn phiên cũ không mất tiến độ từ. Quy tắc xóa bộ thẻ giữ nguyên: bộ đã có học viên học thì không xóa được, và chỉ người đã lật hết thẻ mới luyện được. Bổ sung hai bảng mới vào chỗ kiểm và dọn khi xóa nội dung.

### 8.2 Backend

- Module `lms`, vì cổng quyền và tiến độ thẻ từ ở đó. Đọc thẻ qua `FlashcardReader` (`catalog/api`), không gọi repository của module khác (`ModuleBoundaryTest`).
- Tách kiểm quyền trong `FlashcardStudyService.require` thành thành phần dùng chung cho cả thẻ và luyện.
- **Strategy:** mỗi dạng một lớp cài `VocabTaskBuilder` với ba việc: thẻ này dùng được không, dựng câu, chấm câu. Thêm dạng mới là thêm một lớp.
- `VocabSessionPlanner` chọn từ và dạng: hàm thuần, nhận bộ sinh ngẫu nhiên từ ngoài để test được. `VocabPracticeService` lo phiên và giao dịch.
- Xem trước ở CMS gọi cùng planner. Đặt planner và các builder ở `catalog` để `catalog` không phải gọi ngược `lms`; `lms` dùng qua interface trong `catalog/api`.
- Xong phiên thì phát sự kiện `VocabPracticeCompleted`; `RetentionListener` cộng XP và Streak sau commit.

### 8.3 API

| Phương thức | Đường dẫn | Việc |
|---|---|---|
| GET | `/api/me/flashcard-sets/{id}` | Có sẵn; thêm `practice: {available, openSession}` |
| POST | `/api/me/flashcard-sets/{id}/practice` | Trả phiên đang mở hoặc tạo mới |
| GET | `/api/me/vocab-practices/{sessionId}` | Tải phiên và các câu đã trả lời |
| POST | `/api/me/vocab-practices/{sessionId}/answers` | `{questionId, answer}` hoặc `{questionId, skipped: true}`. Trả đúng/sai, đáp án, câu quay lại nếu có, kết quả phiên nếu đã hết câu |
| PUT | `/api/admin/cms/flashcard-sets/{id}/practice` | `{enabled}` |
| GET | `/api/admin/cms/flashcard-sets/{id}/practice-preview` | Phiên thử kèm đáp án |

- Đáp án **không** có trong phản hồi trước khi trả lời. Mã lựa chọn và mã chữ cái là mã ngẫu nhiên trong phiên, không dùng mã thẻ hay vị trí gốc vì lộ đáp án.
- Câu quay lại có `questionId` riêng nên gửi lại request không bị nhầm với lần trả lời thứ hai.

### 8.4 Web

- Đường dẫn `/the-tu/:setId/luyen`, thư mục `features/flashcards`.
- Dùng lại thành phần câu hỏi đang có: Chọn nghĩa, Chọn ảnh, Nghe chọn từ dùng trắc nghiệm một đáp án; Nối cặp, Sắp xếp, Điền chỗ trống dùng thành phần cùng tên. Chỉ viết mới khung phiên, nút nghe và màn kết quả.
- Chưa có Figma cho màn này: theo kiểu màn thẻ từ hiện tại.

### 8.5 Yêu cầu P0 áp dụng sẵn

- Ghi câu trả lời khóa dòng phiên, nên hai request cùng lúc không đè nhau và không cộng đôi.
- Giới hạn kích thước câu trả lời; mã câu, mã lựa chọn lạ bị từ chối 400.
- Tạo phiên đọc tối đa số thẻ của một Topic trong số câu truy vấn cố định, không truy vấn theo từng thẻ.
- Việc dọn phiên chạy nền theo lô.
- Migration chỉ thêm cột có mặc định và bảng mới; bản cũ của ứng dụng vẫn chạy được.

## 9. Tiêu chí xong

**Sinh câu (test đơn vị)**
1. Bộ 10 thẻ chỉ có từ và nghĩa: phiên đầu gồm Chọn nghĩa và Nối cặp; từ đã đúng một lần thì gặp Xếp chữ. Bộ 4 thẻ không có Nối cặp.
2. Thẻ thiếu ảnh, audio hoặc ví dụ không bao giờ nhận dạng cần dữ liệu đó.
3. Hai thẻ có nghĩa "to, lớn" và "lớn" không cùng xuất hiện trong một câu chọn nghĩa hay nối cặp.
4. Ví dụ dùng *analyzed* cho thẻ *analyze* không sinh câu Điền từ; ví dụ có từ nằm trong từ khác (*art* trong *party*) cũng không.
5. Chữ xáo luôn khác từ gốc.
6. Từ sai lần trước đứng đầu phiên sau; từ đúng 3 lần lên bậc 3, hoặc lùi bậc khi thiếu dữ liệu.

**API**
7. Phản hồi trước khi trả lời không chứa đáp án hay mã thẻ.
8. Người khác mở phiên nhận 404; hết hạn khóa, unit khóa, bộ tắt luyện đều bị từ chối.
9. Hai request tạo phiên cùng lúc ra một phiên; hai request trả lời cùng câu chỉ cộng một lần.
10. Sửa, xóa thẻ giữa phiên không làm lỗi phiên.
11. XP cộng đúng một lần cho mỗi bộ; phiên luyện không đổi trạng thái xong unit.
12. Số câu truy vấn khi tạo phiên không tăng theo số thẻ.

**Web**
13. Làm trọn phiên bằng bàn phím và trên màn 360px.
14. Mất mạng khi gửi thì không mất câu trả lời; tải lại trang thì vào đúng câu.
15. CMS: bật, tắt, xem trước, thấy thẻ có ví dụ không dùng được.

## 10. Chia việc

| Đợt | Nội dung | Kết quả |
|---|---|---|
| 1 | Migration, planner, 6 dạng, API học viên, XP | Test 1–12 đạt |
| 2 | Màn luyện và màn kết quả trên web | Học viên luyện được với bộ đã bật |
| 3 | CMS: công tắc, tóm tắt dữ liệu, xem trước | Người soạn tự bật |

Đợt 2 và 3 làm song song được sau khi chốt API ở đợt 1. Cả ba đợt xong mới đưa tới học viên, vì công tắc mặc định tắt.

## 11. Câu chữ đề xuất cho PRD/SRS

Chỉ chép vào khi chủ dự án cho phép.

**PRD, sau FR-LMS-07:**

> * **FR-LMS-08 (Luyện từ thẻ từ):** Học xong bộ thẻ từ, học viên luyện ngay các từ đó bằng bài tự sinh: chọn nghĩa, chọn ảnh, nối cặp, nghe chọn từ, xếp chữ, điền từ vào câu. Từ chưa thuộc được hỏi trước và hỏi dễ hơn.

**SRS, dòng mới sau FR-LMS-07:**

> | **FR-LMS-08** | Luyện từ thẻ từ | **Tác nhân:** học viên; người soạn nội dung có quyền (FR-LMS-06). Hệ thống tự sinh câu từ dữ liệu của thẻ: Chọn nghĩa, Chọn ảnh, Nối cặp, Nghe chọn từ, Xếp chữ, Điền từ; thẻ thiếu dữ liệu của dạng nào thì bỏ dạng đó. **Điều kiện:** người soạn đã bật, học viên đã lật hết thẻ, bộ đủ số thẻ khác nghĩa (mặc định 4). **Luồng:** mỗi phiên mặc định 10 từ, ưu tiên từ sai và từ chưa luyện; từ đúng nhiều lần thì gặp dạng khó hơn; chấm ngay từng câu; từ sai quay lại một lần cuối phiên; kết quả tính theo lần trả lời đầu. Không gọi AI, không trừ lượt, không tính vào điều kiện xong unit. XP cộng một lần cho mỗi bộ. **Luồng soạn:** bật/tắt theo bộ, xem trước câu tự sinh, thấy thẻ thiếu dữ liệu. **Lỗi:** thoát giữa chừng thì làm tiếp; audio hoặc ảnh không tải được thì cho bỏ qua, không tính từ đó; người soạn sửa thẻ thì phiên đang mở giữ nội dung cũ. |

FR-LMS-07 thêm một câu: "Luyện tập các từ của bộ: FR-LMS-08."

## 12. Cần chủ dự án chốt

Đặc tả đang viết theo cột Đề xuất.

| # | Câu hỏi | Đề xuất | Nếu chọn khác |
|---|---|---|---|
| 1 | Người soạn phải bật từng bộ, hay tự bật cho mọi bộ? | Phải bật, vì máy không nhận ra hết từ đồng nghĩa, cần người xem trước | Tự bật: có bài ngay cho mọi bộ, chấp nhận có câu hai đáp án đúng |
| 2 | Luyện có bắt buộc để xong unit không? | Không, giữ D-257 | Bắt buộc: phải sửa FR-LMS-04, và học viên đang học bị thêm điều kiện |
| 3 | XP cộng thế nào? | Một lần mỗi bộ | Mỗi phiên: khuyến khích ôn lại, nhưng dễ cày điểm bảng xếp hạng |
| 4 | Cho phép thêm FR-LMS-08 vào PRD/SRS theo mục 11? | Có | Chưa cho phép thì chưa code |
