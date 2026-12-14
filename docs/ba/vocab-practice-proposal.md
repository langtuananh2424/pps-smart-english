# Đề xuất: Luyện tập từ vựng

> **Trạng thái:** đề xuất chờ chủ dự án duyệt (2026-11-30). Chưa có FR trong PRD/SRS, **chưa code**. Duyệt thì ghi thành D-xx và xin phép bổ sung PRD/SRS.
> **Ưu tiên:** việc sau MVP; hiện ưu tiên khóa học, bài giảng, bài tập.
> **Mục tiêu:** nhiều cách luyện từ vựng (nhận diện, chính tả, ngữ cảnh, phát âm) trong giao diện tối giản, vào là biết bấm gì, trên Web và Mobile.

---

## 1. Giải quyết bài toán "Ngợp chữ & Không biết bắt đầu từ đâu"

Hầu hết các website học tiếng Anh truyền thống gây chán và ngợp ngay từ giây đầu tiên vì:
- Hiện cùng lúc quá nhiều bảng biểu, danh sách từ dài dằng dặc, phiên âm/ví dụ/ngữ pháp dàn trải trên một trang.
- Bày quá nhiều chế độ (*Flashcard, Quiz, Nghe, Viết, Nối từ, Trò chơi...*) bắt người học phải tự chọn trước khi học.
- Nhắc thuật toán ôn tập quá lộ liễu (nhiều số ngày, cấp độ, bộ lọc phức tạp).

Để tránh hoàn toàn lỗi này trên cả **Web** và **Mobile**, thiết kế đề xuất tuân thủ **5 nguyên tắc UX**:

| Nguyên tắc | Cách áp dụng cụ thể |
|---|---|
| **1. Một việc chính trên một màn hình** | Mở mục Từ vựng chỉ có **1 nút CTA chính** (*"Ôn ngay 12 từ"* hoặc *"Học 5 từ mới"*). Người học không phải suy nghĩ *"hôm nay bấm vào đâu"*. |
| **2. Bộc lộ từng lớp (Progressive Disclosure)** | Trên thẻ từ mới chỉ hiện **Từ + Phiên âm IPA + Nút loa + 1 nghĩa ngắn gọn**. Câu ví dụ, Collocation, Word Family, từ đồng nghĩa nằm ở mặt sau hoặc nút mở rộng. |
| **3. Tự động xoay vòng phương pháp (Smart Mix)** | Không bắt người học chọn giữa 8–10 chế độ. Hệ thống **tự động đổi dạng bài** theo cấp độ thuộc của từng từ (câu này ghép cặp, câu sau xếp chữ, câu sau điền vào ngữ cảnh). |
| **4. Phiên học siêu ngắn (3–5 phút)** | Mặc định **5 từ mới/phiên** hoặc **10–15 lượt ôn/phiên**, có thanh tiến độ rõ ràng để người học luôn thấy đích đến rất gần. |
| **5. Ẩn hoàn toàn thuật toán (Invisible SRS)** | Thuật toán lặp lại ngắt quãng chạy ngầm. Không hiển thị các nhãn gây áp lực như *"Ôn lại sau 4 ngày 12 giờ"* trên nút bấm. |

---

## 2. Tổng hợp các phương pháp luyện từ vựng từ các app nổi bật

### 2.1. Bảng đối chiếu cách làm của các app hàng đầu

| App | Thế mạnh cốt lõi | Cách giữ giao diện gọn & không ngợp | Điểm đáng học cho PPS Smart English |
|---|---|---|---|
| **MochiMochi** | "Thời điểm vàng" (nhắc ôn ngay trước lúc quên) + 5 cấp độ trí nhớ | Chia từ thành bộ nhỏ 10–15 từ; biểu đồ 5 cột màu trực quan thay cho bảng số liệu | Biểu đồ 5 cấp độ từ vựng + cơ chế gom từ sắp quên thành 1 phiên ôn duy nhất |
| **Lingvist** | Học từ qua câu ngữ cảnh điền khuyết + kiểm tra loại trừ từ đã biết | Giao diện siêu tối giản, gần như chỉ có 1 câu + 1 ô gõ từ | Kiểm tra từ trong câu ngữ cảnh thật (rất hợp IELTS) + tự bỏ qua từ quá dễ |
| **Duolingo** | Xoay vòng micro-drills liên tục (nghe, nối, xếp chữ, dịch, nói) | Mỗi màn chỉ đúng 1 câu hỏi, nút to, âm thanh & motion phản hồi tức thì | Cơ chế **Smart Mix** tự đổi dạng bài trong 1 phiên; giữ nhịp nhanh và vui |
| **Drops** | Học nhanh 5 phút/ngày bằng hình ảnh & thao tác vuốt/chạm | Hạn chế tối đa chữ viết; thao tác 1 ngón tay trên mobile | Thiết kế tối giản chữ, ưu tiên chạm/kéo nhanh trên mobile |
| **ELSA Speak** | Chấm phát âm từng âm vị (IPA/GOP) gắn trực tiếp với từ đang học | Thanh phản hồi xanh/đỏ ngay trên từng âm tiết của từ | Tận dụng `FR-AI-05` (chấm phát âm từng từ) làm bài tập *Nói từ* trong phiên ôn |
| **Cake / Memrise** | Học từ qua video clip ngắn của người bản xứ + chạm phụ đề lưu từ | Video nửa trên, câu thoại ngắn nửa dưới | Tận dụng `FR-LMS-02` (phụ đề tương tác + popup từ vựng ở video bài giảng) |
| **Anki (FSRS)** | Thuật toán FSRS tối ưu lịch ôn chính xác hơn SM-2 | *(Anki gốc khá rối)* — bản hiện đại ẩn thông số, chỉ giữ 3 nút đánh giá | Dùng **FSRS** làm engine lập lịch ở backend nhưng ẩn hoàn toàn sự phức tạp ở UI |
| **Vocabulary.com** | Học sắc thái từ, đồng nghĩa, collocation và từ học thuật | Giải thích ngắn gọn, hỏi bằng câu tình huống thực tế | Cực kỳ phù hợp cho dải band IELTS 5.0 → 7.5+ (tiêu chí Lexical Resource) |

---

### 2.2. Danh sách đầy đủ các dạng bài luyện từ vựng nên có

Thay vì tách thành nhiều màn hình, tất cả **10 dạng bài** dưới đây được đóng gói thành các "viên gạch" chạy trong **cùng một khung làm bài tập trung** (dùng lại kiểu câu có sẵn, tên kiểu theo `question-type-mapping.md`):

| # | Dạng bài | Cách người học tương tác | Tác dụng ghi nhớ | Mức sẵn sàng trong code |
|---|---|---|---|---|
| 1 | **Flashcard đa giác quan** | Nghe audio + nhìn từ/IPA/ảnh → chạm bất kỳ đâu để lật xem nghĩa, collocation, ví dụ → chọn *Chưa nhớ / Nhớ rồi* | Tiếp xúc ban đầu, kích hoạt thính giác + thị giác | Mới: kiểu Flashcard (không chấm) |
| 2 | **Nghe / Nhìn từ chọn nghĩa** | Nghe phát âm hoặc nhìn từ → chọn 1 trong 4 nghĩa (`MCQ`) | Nhận diện nhanh nghĩa của từ | Có: `CONNECTIVE_MCQ` (+ audio câu) |
| 3 | **Nhìn nghĩa / Nghe chọn từ** | Đọc nghĩa tiếng Việt (hoặc định nghĩa Anh-Anh đơn giản) → chọn từ đúng | Liên kết ngược Nghĩa → Mặt chữ | Có: `CONNECTIVE_MCQ` |
| 4 | **Ghép cặp nhanh (Speed Match)** | Nối 4–5 cặp Từ ↔ Nghĩa (hoặc Từ ↔ Đồng nghĩa) bằng chạm/nối dây | Tạo nhịp nhanh, phản xạ mắt-tay | Có: `CONNECTIVE_MATCH` |
| 5 | **Xếp chữ cái (Letter Order)** | Chạm các chữ cái xáo trộn để ghép thành từ đúng | Nhớ chính tả mà không mệt khi gõ trên điện thoại | Có: `LETTER_ORDER` |
| 6 | **Chép chính tả từ đơn (Dictation)** | Nghe audio đọc từ (kèm gợi ý số chữ cái hoặc 1–2 chữ cái đầu) → gõ lại từ đúng | Rèn nghe-viết chính xác cho IELTS Listening | Có: `DICTATION` |
| 7 | **Điền từ vào ngữ cảnh (Cloze)** | Đọc 1 câu tiếng Anh khuyết 1 chỗ trống (có gợi ý nghĩa hoặc hộp từ) → điền/chọn từ đúng dạng | Biết cách dùng từ trong câu thật, nhớ giới từ đi kèm | Có: `CONNECTIVE_CLOZE`, `FILL_TEXT`, `WORD_BANK` |
| 8 | **Collocation & Word Family** | Chọn từ kết hợp tự nhiên (*make / do / take* + danh từ) hoặc chọn đúng từ loại (*analyze / analysis / analytical*) vào câu | Ăn điểm Lexical Resource & Grammar trong IELTS | Có: `CONNECTIVE_MCQ`, `FILL_TEXT` |
| 9 | **Paraphrase / Đồng nghĩa (IELTS)** | Cho câu gốc trong bài đọc/viết → chọn từ/cụm đồng nghĩa phù hợp sắc thái | Phục vụ trực tiếp IELTS Reading & Writing | Có: `CONNECTIVE_MCQ`, `CONNECTIVE_MATCH` |
| 10 | **Đọc to từ / Đặt câu ngắn (Speaking/AI)** | Đọc to từ vào micro để Cam chấm phát âm từng âm (`FR-AI-05`), hoặc nói/viết 1 câu ngắn chứa từ mục tiêu | Chuyển từ vựng thụ động thành từ vựng chủ động | Có `SPEAKING`, `WRITING`; đọc to từng từ là FR-AI-05 (điểm vào là popup giải nghĩa theo D-173; còn chờ Q-32..Q-36) |

---

## 3. Kiến trúc "Tháp 5 cấp độ" — Đa dạng nhưng không rối

Để người học **vừa được luyện đủ mọi phương pháp, vừa không bị hỏi "muốn luyện kiểu nào?"**, hệ thống tự động chọn dạng bài dựa trên **Cấp độ trí nhớ (Level 1 → 5)** của từng từ:

```
Level 1 (Mới gặp)      →  Flashcard lật thẻ + Nghe chọn nghĩa (MCQ)
Level 2 (Nhận mặt)     →  Ghép cặp nhanh (Match) + Nhìn nghĩa chọn từ (MCQ)
Level 3 (Nhớ mặt chữ)  →  Xếp chữ cái (Letter Order) + Nghe chép chính tả (Dictation)
Level 4 (Hiểu ngữ cảnh)→  Điền từ vào câu (Cloze) + Collocation / Word Family / Đồng nghĩa
Level 5 (Thành thạo)   →  Phát âm chuẩn (Speaking gate) + Ôn giãn cách dài hạn (FSRS)
```

**Cơ chế vận hành tự động:**
- Khi bấm **1 nút "Bắt đầu ôn"**, hệ thống bốc ra ~10 từ đến hạn (hoặc 5 từ mới) và tự động trộn các dạng bài tương ứng với Level hiện tại của từng từ.
- Nếu trả lời đúng: từ tăng Level (hoặc giãn lịch ôn dài hơn theo FSRS).
- Nếu trả lời sai: từ hạ Level và xuất hiện lại ở cuối phiên bằng dạng dễ hơn (nhắc lại ngay trong phiên để không quên).

---

## 4. Thiết kế giao diện tối giản (Web & Mobile Flutter)

### 4.1. Các điểm vào tự nhiên (Không thêm tab rối mắt)
1. **Trang chủ (`TodayTasks`):** Hiện 1 thẻ gọn *"Ôn từ vựng · 12 từ đến hạn (~3 phút)"* khi có từ cần ôn.
2. **Màn Bài giảng / Bài tập:**
   - Có lối vào *"Từ vựng của Topic này"* (chỉ hiện số từ, ví dụ `15 từ · Đã thuộc 8`).
   - Khi chạm từ trên phụ đề video (`FR-LMS-02`) hoặc bài đọc IELTS → hiện popup gọn gồm: **Từ · IPA · Loa · Nghĩa · nút `[+ Lưu từ]`**.
3. **Tự động thu gom từ sai:** Từ viết sai ngữ pháp/từ vựng ở Writing, phát âm sai ở Speaking, hoặc làm sai ở bài tập từ vựng có thể bấm `[+ Lưu để ôn]` (hoặc tự động đưa vào nhóm *Từ hay sai*).

### 4.2. Màn hình Hub Từ vựng (`/tu-vung` — Tối đa 3 khối)
Để tránh cảm giác "bị dội chữ" khi mở vào:
- **Khối 1 — Hero hành động duy nhất:**
  - Khi có từ đến hạn ôn: Hiện *"Thời điểm vàng: 12 từ sắp quên"* + **1 nút cam lớn `Ôn tập ngay (~3 phút)`**.
  - Khi không có từ đến hạn: Hiện bộ tiếp theo đang học dở + **1 nút `Học 5 từ mới`**.
- **Khối 2 — Biểu đồ 5 cấp độ trí nhớ (kiểu MochiMochi):**
  - 5 cột nhỏ từ Level 1 đến Level 5 + tổng số từ đã lưu. Chạm vào cột nào mới mở danh sách từ của cấp độ đó (tránh đổ toàn bộ danh sách từ ra màn hình chính).
- **Khối 3 — Bộ từ theo Khóa/Topic (và Sổ từ cá nhân):**
  - Danh sách thẻ gọn giống `CourseCard`: Tên chủ đề + `12/20 từ` + thanh tiến độ.

### 4.3. Màn hình Phiên luyện tập (Focus Mode)
- Dùng chung cấu trúc `PlayHeader` (nút quay lại `‹` + thanh tiến độ phiên + tắt/bật âm thanh) và vùng nội dung giữa trang giống `PracticePage`.
- **Mỗi màn hình chỉ 1 thẻ từ hoặc 1 câu hỏi.**
- Cuối phiên hiện màn tổng kết nhẹ nhàng: số từ vừa ôn, số từ lên cấp, `+XP`, giữ `Streak`, và nút `Ôn tiếp` / `Hoàn thành`.

### 4.4. Khi học viên muốn học / ôn nhiều từ hơn (Mở rộng không giới hạn)
Thiết kế "bắt đầu nhẹ nhàng" chỉ là **mặc định ban đầu** để tránh ngợp; học viên muốn học nhiều hoặc ôn thi IELTS gấp vẫn mở rộng được ngay qua 4 cơ chế (không làm rối màn hình chính):
1. **Vòng lặp học tiếp ở cuối phiên:** Ngay sau khi xong 1 phiên (5 từ mới hoặc 10–15 từ ôn), màn tổng kết luôn có nút **`Học thêm 5 từ nữa`** / **`Ôn tiếp 10 từ`** bên cạnh nút `Hoàn thành` — bấm tiếp liên tục bao nhiêu vòng tùy thích, không giới hạn lượt.
2. **Ôn thêm ngoài lịch (Cram Mode — kiểu Anki Custom Study):** Khi đã ôn hết toàn bộ từ đến hạn (`0 từ đến hạn`), Hero Card chuyển sang *"Đã hoàn thành mục tiêu hôm nay"* kèm 2 nút: **`Học tiếp từ mới`** và **`Ôn thêm từ yếu / Ôn trước lịch`** (ưu tiên từ Level 1–2 hoặc từ hay sai; chế độ ôn thêm này không làm xáo trộn lịch FSRS chính thức).
3. **Luyện chủ động theo Topic hoặc Cấp độ trí nhớ:**
   - Bấm vào bất kỳ Topic/Bộ từ nào trong Khối 3 → có nút **`Luyện bộ này`** hoặc **`Học từ mới trong bộ`** để cày sâu theo chủ đề.
   - Bấm vào cột **Level 1 / Level 2** trong Khối 2 → có nút **`Ôn riêng nhóm từ này`** để xử lý dứt điểm nhóm từ hay quên.
4. **Tùy chỉnh "Nhịp độ học" trong Cài đặt:** Cho phép đổi khẩu phần mặc định mỗi phiên: *Nhẹ nhàng (5 từ mới/phiên, mặc định)* · *Tăng tốc (10 từ/phiên)* · *Cấp tốc ôn thi (15–20 từ/phiên)*.

---

## 5. Thuật toán lập lịch: Chọn FSRS thay cho SM-2

- **Vấn đề của SM-2 (Anki cũ):** Dễ rơi vào *"Ease Hell"* — chỉ cần quên 1–2 lần, khoảng cách ôn bị co cụm lại mãi, khiến người dùng bị dồn quá nhiều thẻ ôn mỗi ngày và dễ bỏ app.
- **Lợi ích của FSRS (Free Spaced Repetition Scheduler):** Mô hình 3 tham số *(Difficulty, Stability, Retrievability)* dự đoán đường cong quên chính xác hơn, **giảm 15–20% số lượt ôn thừa** để đạt cùng tỉ lệ ghi nhớ.
- **Cách giấu độ phức tạp với người dùng:**
  - Mặc định tỷ lệ ghi nhớ mục tiêu `90%` (Balanced).
  - Trong phần cài đặt từ vựng (ẩn trong nút bánh răng), chỉ hỏi 1 câu đơn giản nếu người dùng muốn chỉnh: *Nhẹ nhàng (85%) / Cân bằng (90%) / Ôn thi cấp tốc (95%)*.

---

## 6. Lộ trình triển khai đề xuất (Theo từng giai đoạn)

| Giai đoạn | Phạm vi | Tận dụng gì có sẵn | Giá trị mang lại |
|---|---|---|---|
| **Phase 1 (MVP gọn, ra nhanh)** | Bộ từ vựng theo Topic (`10–15 từ/bộ`) + Flashcard 2 mặt + **Smart Mix 4 dạng sẵn có** (`MCQ`, `Match`, `LetterOrder`, `FillText`/`WordBank`) + Hub tối giản 3 khối | Tái sử dụng 4 renderer bài tập, `PlayHeader`, `sfx`, `Streak/XP`, `TodayTasks` | Học viên có ngay trải nghiệm luyện từ vựng đa dạng mà giao diện cực gọn |
| **Phase 2 (Giữ chân & Cá nhân hóa)** | Bộ lập lịch **FSRS** + "Thời điểm vàng" nhắc ôn + **Sổ từ cá nhân** (lưu từ popup phụ đề `FR-LMS-02` & bài đọc IELTS) + Tự gom từ hay sai | Kết hợp `FR-LMS-02`, Web Push (`D-91`) | Học viên tự tích lũy vốn từ riêng, quay lại đều đặn 3–5 phút/ngày |
| **Phase 3 (Chuyên sâu IELTS & Speaking)** | Dạng bài **Collocation / Word Family / Paraphrase** + Tích hợp **chấm phát âm từng từ (`FR-AI-05`)** + Đặt câu ngắn có AI kiểm tra ngữ cảnh | Kết hợp `FR-AI-05`, hạ tầng Writing/Speaking AI | Chuyển từ vựng từ *nhận biết* sang *dùng được trong IELTS Writing & Speaking* |

---

## 7. Các điểm cần chủ dự án chốt trước khi đưa vào PRD/SRS

Nguồn từ đã có trong hệ thống: glossary bài giảng `lesson_glossary` do Biên tập viên nhập (D-175) và bảng từ điển `dictionary_entries` nạp từ Wiktionary (D-172, ghi nguồn "Wiktionary, CC BY-SA 4.0"). Bộ từ theo Topic có thể lấy thẳng từ glossary của các bài giảng trong Topic.

1. **Phạm vi triển khai đầu tiên:** Chốt làm **Phase 1** trước hay gộp luôn **Phase 1 + FSRS/Sổ từ (Phase 2)**?
2. **Nguồn dữ liệu bộ từ vựng:** lấy từ glossary bài giảng (`lesson_glossary`) của Topic, Phòng Đào tạo nhập thêm bộ riêng qua CMS, hay có thêm bộ từ IELTS dùng chung (ví dụ *Academic Word List*)?
3. **Quyền truy cập:** Học viên chưa mua khóa có được học thử bộ từ vựng của Topic học thử không (đồng bộ với cơ chế học thử `trialLessonCount` hiện tại)?
4. **Cấu hình nút đánh giá trên Flashcard:** Dùng **2 nút** (*Chưa nhớ / Nhớ rồi*) cho tối giản tuyệt đối hay **3 nút** (*Quên / Nhớ tạm / Rất dễ*)?
