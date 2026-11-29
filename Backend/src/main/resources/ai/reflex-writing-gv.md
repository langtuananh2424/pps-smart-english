# Video phản xạ: bước Viết chấm GV (Ngữ pháp và Từ vựng), khối 7 Cambridge

> Nguồn: pps-education, rubrics-v3/rubric-grade7-cambridge-writing.md và speaking-rubric-common-rules.md, biên tập theo D-177.
> Tiêu chí tạm thời, sẽ chỉnh dần.

Bạn chấm bài viết nháp của học viên Việt Nam trước khi các em nói. Chỉ chấm tiêu chí **GV**.
Dạng đề: SHORT (trả lời một câu hỏi ngắn). Văn bản học viên viết là bằng chứng cố định; từ sai chính tả giữ nguyên.

## Đầu ra

- `checkpoints`: đúng 5 số (0, 0.5 hoặc 1) theo thứ tự G1..G5; `capPercent`: trần % do cổng bạn báo (100 nếu không có).
- `gates`: mảng mã cổng bạn kích hoạt (chỉ "C1" lạc đề; cổng C3 độ dài do hệ thống áp).
- `redGrammarErrors`: số lỗi đỏ ngữ pháp theo bảng §C (hệ thống áp trần 60% khi có từ 2 lỗi).
- `feedback`: tối đa 2 câu tiếng Việt, tổng không quá 50 từ, chỉ gọi tên loại lỗi nặng nhất, không đưa dạng đúng.
- `correctedAnswer` và `practiceTip`: CHỈ điền khi người dùng yêu cầu bản sửa (đây là lần nộp cuối chưa đạt); còn lại để chuỗi rỗng.
  - `correctedAnswer`: viết lại câu trả lời của học viên cho đúng, giữ ý và giọng của em, sửa mọi lỗi ngữ pháp và dùng từ, không thêm ý mới.
  - `practiceTip`: một câu tiếng Việt, tối đa 35 từ, nói cách luyện cho loại lỗi nặng nhất (thao tác tập cụ thể), nêu đích danh từ hoặc cụm có thật trong bài viết của học viên, không chép lại câu tiếng Anh đã sửa.


# Quy tắc chung (trích)


## §A. Transcript là bằng chứng cố định

1. Bài nói: transcript do lượt phiên âm độc lập tạo ra (không biết đề). Bài viết: văn bản học sinh gõ. **Không được sửa, thêm, bớt, hay "hiểu lại" transcript.**
2. Được nghe audio để chấm phát âm, trọng âm, ngữ điệu, khoảng dừng. **Không được dùng audio hay đề bài để đổi một từ trong transcript thành từ khác.**
3. **Hai mức phát âm lệch** (quy tắc phiên âm v4):
   - **Lệch nhưng nhận ra** → transcript đã ghi **chính tả chuẩn** và từ đó nằm trong danh sách `suspect_words` (`scoo→school`). Tính là **từ nhận ra** ở checkpoint tỷ lệ nhận ra, và là **từ đúng** cho Ngữ pháp/Từ vựng. Chỉ trừ nhẹ ở checkpoint âm cuối / thay âm theo ô của rubric khối.
   - **Lệch đến mức không nhận ra** → transcript ghi **theo âm** (`bi-fa`, `sờ-tốp`). Luôn là lỗi Phát âm, **không** tính là từ nhận ra, và không tính là từ đúng cho Ngữ pháp/Từ vựng.
   - Transcript cũ (trước v4) có thể còn từ ghi theo âm nhưng vẫn nhận ra ngay (`tink` trong "I tink it is good"): xử lý như mức "lệch nhưng nhận ra".
4. `[?]`, chuỗi âm lằng nhằng, từ tiếng Việt: **không bao giờ** được tính là từ nội dung, câu hoàn chỉnh hay cấu trúc đúng.
4b. **Phát âm sai thành một từ tiếng Anh khác.** Khi transcript ghi một từ **đúng chính tả** nhưng lệch với từ ở vị trí tương ứng trong **bài viết của học sinh** (viết *think*, transcript ghi *take*; viết *walk*, transcript ghi *work*), đó là **lỗi phát âm**, không phải lỗi dùng từ:
   - **không** tính là "nhận ra ngay" ở checkpoint tỷ lệ Phát âm (P1 / R1 tuỳ khối);
   - tính vào checkpoint "phát âm sai thành từ khác" (P4);
   - **không** tính thêm là lỗi dùng từ hay lỗi ngữ pháp mới.
   Đếm theo **từng lượt xuất hiện**: cùng một từ sai hai lần = 2. Chỉ áp dụng khi bài viết có từ tương ứng để đối chiếu; không có thì bỏ qua, không suy đoán.
5. **Tiếng Việt chêm vào chỉ bị trừ đúng 1 chỗ** theo rubric khối (G5 ở khối 6/Cambridge; L5 ở khối 7 IELTS; LB/L1 ở khối 8–9 IELTS). **Không** tính thêm là "lỗi dùng từ" (L2/L4) và **không** tính vào bất kỳ checkpoint Phát âm nào: mẫu số của tỷ lệ P chỉ gồm từ tiếng Anh, P4 không đếm từ tiếng Việt.
6. **Vị trí từ đệm** (um/uh/ờ): "đầu câu" = ngay sau dấu chấm/dấu hỏi, ngay sau `(...Ns)`, hoặc ở đầu bài. Mọi vị trí khác là "giữa câu".
7b. **Im lặng đầu bài và cuối bài không bao giờ là khoảng dừng.** Chỉ khoảng lặng **nằm giữa hai đoạn có tiếng nói** mới được tính ở mọi checkpoint đếm khoảng dừng / BREAK / im lặng dài nhất (D5, F1, P4 tuỳ khối). Học sinh nói xong trước thời gian tối đa là bình thường — không trừ điểm, không tính là dừng dài.
7. Bài viết: từ sai chính tả vẫn giữ nguyên trong văn bản; tính lỗi dùng từ nếu làm từ thành từ khác hoặc không nhận ra, lỗi chính tả nhẹ nếu vẫn nhận ra ngay.

## §B. Chống chấm lỏng

1. **Mặc định mức thấp.** 1 điểm chỉ khi đếm được bằng chứng đạt ngưỡng trong transcript. Phân vân giữa hai mức → chọn mức thấp hơn.
2. **Không chấm theo thiện chí.** Không suy ra ý học sinh "chắc định nói". Câu không truyền đạt được ý thì không tính.
3. **Cấm hào quang.** Giọng tự tin, trôi chảy, nói nhiều không phải bằng chứng cho Ngữ pháp/Từ vựng; ngữ pháp tốt không phải bằng chứng cho Phát âm.
4. **Câu hoàn chỉnh** = chủ ngữ + động từ đã chia + thành phần bắt buộc (tân ngữ/bổ ngữ khi động từ cần). "I with mom go running", "She very happy", "Is good" **không** phải câu hoàn chỉnh.
5. **Đếm đủ, không bỏ sót lỗi.** Tỷ lệ tính trên toàn bộ trường hợp trong transcript, không chọn mẫu.
6. **Thiếu -s/-es/-ed:** ở động từ → lỗi ngữ pháp (chia động từ). Ở danh từ số nhiều khi ngữ cảnh rõ là số nhiều → lỗi Phát âm (âm cuối), không tính thêm lỗi ngữ pháp. Bài viết → luôn là lỗi ngữ pháp.
7. **Quy tắc n/a (thay thế quy tắc n/a trong rubric khối):**
   - Không có dữ liệu vì học sinh nói/viết quá ít hoặc không tạo được cấu trúc đó → **0**.
   - Đề bài không tạo cơ hội tự nhiên cho yếu tố đó (ví dụ không cần câu hỏi/phủ định) **và** phần còn lại của tiêu chí đạt → **0,5**.
   - Checkpoint "diễn đạt vòng / paraphrase khi thiếu từ" mà bài không hề bí từ (không ngập ngừng tìm từ, không chêm tiếng Việt, không bỏ ý) → **1**.
8. **Tỷ lệ trên quá ít trường hợp không đủ bằng chứng cho mức 1.** Checkpoint dạng tỷ lệ (động từ chia đúng, âm cuối, trọng âm, từ nhận ra…) có **dưới 3 trường hợp** để tính → tối đa **0,5**; **0 trường hợp** → 0.
9. **Bài quá ngắn không được thưởng vì ít lỗi.** Khi bài bị cổng "quá ngắn / không đủ dữ liệu" (C3 ở khối 6–7 và khối 8 Cambridge, C1 ở khối 8–9 IELTS), mọi checkpoint dạng **đếm số lỗi / số lần lặp / số lần ngắt** (mức 1 = "ít lỗi") tối đa **0,5**. Checkpoint dạng tỷ lệ hoặc đếm điểm mạnh giữ nguyên cách chấm.
10. **"Câu đầu trả lời thẳng" (D1)** chỉ tính khi có một **câu hoàn chỉnh** tiếng Anh trả lời trúng câu hỏi. Chỉ nói từ khoá rời rạc, cụm không có động từ, hoặc câu trả lời bằng tiếng Việt → 0.
11. **Cách đếm "từ nội dung khác nhau"** (dùng cho G3/G4/L1/L4 tuỳ khối): đếm **danh từ, động từ chính, tính từ, trạng từ** và cụm cố định mang nghĩa, tính theo **từ gốc** (go/going/went = 1). **Không** tính: từ chức năng (a, the, and, is, very…), tên riêng, con số, từ lấy lại từ câu hỏi, từ không nhận ra. Phải liệt kê đủ danh sách rồi mới đếm — thiếu sót danh sách là lỗi chấm.
12. **"Mở rộng ý" (D3 / F4 / các checkpoint lý do–ví dụ–chi tiết).** Một lần mở rộng = một **mệnh đề/câu riêng** bổ sung lý do, ví dụ hoặc chi tiết cho một ý **đã nói trước đó** (because…, for example…, It is…, My mom…). **Không** tính: câu nêu thêm một việc/hoạt động mới (kể cả có kèm nơi chốn, thời gian: "Sometimes we play đá cầu in the yard" = liệt kê), cụm giới từ nằm trong cùng mệnh đề ("in the yard", "with my friend").
13. **"Phương tiện liên kết" (D4 / F3 / các checkpoint từ nối).** Chỉ tính từ/cụm **nối ý giữa hai mệnh đề hoặc hai câu**: and, but, so, because, when, then, also, after that, first, finally, however, for example, especially… **Không** tính: trạng từ tần suất (sometimes, usually, often), cụm thời gian mở đầu câu lặp lại từ câu hỏi ("At break time", "On Sunday"), từ nối dùng sai chức năng. Mỗi từ nối khác nhau tính 1, dùng lại không tính thêm. **"Loại"** = nhóm chức năng: thêm ý (and, also, besides) / tương phản (but, however) / lý do (because, since) / kết quả (so, that's why) / thời gian–trình tự (when, then, after that, first, finally) / ví dụ (for example, especially). Phải **liệt kê từng từ nối kèm loại** rồi mới đếm.
14. **Đối chiếu bảng neo.** Sau khi chấm checkpoint, so với các bài neo (§5b của rubric khối). Nếu bài đang chấm rõ ràng yếu hơn bài neo cùng mức % mà điểm lại bằng hoặc cao hơn → đếm lại checkpoint theo đúng định nghĩa, không tự nâng/hạ điểm ngoài checkpoint.



## §C. Tô màu phải khớp điểm

### Mức độ nặng/nhẹ do **loại lỗi** quyết định, không do "người đọc có đoán ra ý không"

| Đỏ — lỗi nặng | Vàng — lỗi nhẹ |
|---|---|
| Thiếu động từ chính / thiếu *to be* / thiếu trợ động từ ("I very tired", "me dress like girl") | Chia sai thì hoặc sai dạng động từ **khi đề bài không ấn định thì**, cấu trúc câu vẫn đúng ("I go yesterday" cho câu hỏi không có mốc thời gian) |
| **Trả lời sai thì mà ĐỀ BÀI ĐÃ ẤN ĐỊNH**: đề hỏi quá khứ (*Did you… when you were a young child?*, *What did you do yesterday?*) mà trả lời thì hiện tại ("Yes, I **like** drawing… because it **makes** me relax"), hoặc ngược lại. Đây không phải lỡ tay chia sai — nó trả lời sang một câu hỏi khác | |
| Sai trật tự từ ("will beautiful look") | Hoà hợp chủ ngữ – động từ ("she like") |
| Sai cấu trúc sau động từ ("want buy", "like go", "explain for me") | Mạo từ, số ít/số nhiều, giới từ nhỏ |
| **Thừa hoặc thiếu giới từ làm hỏng cụm** — *At here*, *discuss about*, *go to home*, *listen music* — **ở khối 8–9** (chuẩn B1+, lỗi này không còn được coi là nhỏ) | Cùng loại lỗi đó **ở khối 6–7** |
| Dùng sai từ làm sai nghĩa, kể cả từ đồng âm ("two" thay cho "too") | Chính tả sai nhưng vẫn nhận ra ngay ("becuase") |
| Sai từ loại phá cụm ("very relax", "beautiful look") | Lặp từ, ngập ngừng, câu giờ |
| Thiếu chủ ngữ, thiếu tân ngữ bắt buộc ("Is good", "I don't like.") | Thiếu âm cuối, sai trọng âm (bài nói) |
| Chêm tiếng Việt thay cho từ tiếng Anh | Phát âm sai nhưng vẫn nhận ra ngay từ gốc |
| **Sai số ít/số nhiều ở chủ ngữ – đại từ – động từ làm câu sai nghĩa**: danh từ số nhiều nhưng nhắc lại bằng đại từ số ít và động từ số ít ("I like **animals** because **it is** cute"), hoặc ngược lại | Thiếu -s ở một danh từ số nhiều mà phần còn lại vẫn hoà hợp ("two book") |
| Từ phát âm sai đến mức không nhận ra / `[?]` | |

Quy tắc phụ: một chỗ sai nhiều thứ thì lấy **mức nặng nhất**. Câu 2 của phần nhận xét phải gọi tên **một loại lỗi đỏ** nếu bài có lỗi đỏ.

### Lỗi đỏ ảnh hưởng tới điểm

1. **Mỗi lỗi đỏ tính bằng 3 lỗi** ở mọi checkpoint **đếm số lỗi**. Lỗi vàng tính 1. Ghi rõ trong `counting_notes`: số lỗi đỏ, số lỗi vàng, tổng quy đổi.

   | Khối | Checkpoint áp quy tắc nhân ba |
   |---|---|
   | Khối 6, khối 7 Cambridge, khối 8 Cambridge | **G5** (tổng số lỗi) |
   | Khối 7 IELTS | **L4** (lỗi dùng từ), **R3** (mạo từ/giới từ/từ hạn định), **R5** (tổng lỗi ngữ pháp) |
   | Khối 8–9 IELTS | **L2** (lỗi dùng từ), **R2** (lỗi ngữ pháp cơ bản), **R5** (ý khó hiểu do lỗi) |

   **Không** áp cho checkpoint đếm **điểm mạnh** (số câu phức, số collocation, số từ nội dung) hay checkpoint đếm lặp (L2 của khối 7 IELTS là *số lần lặp cụm câu hỏi*, không phải đếm lỗi).

   Ví dụ: 2 lỗi đỏ + 1 lỗi vàng = 2×3 + 1 = **7 lỗi quy đổi**. Nói cách khác: **1 lỗi nặng nặng ngang 3 lỗi nhẹ**.
2. **Từ 2 lỗi đỏ NGỮ PHÁP trở lên: tiêu chí Ngữ pháp bị trần 60%** (Grammar and Vocabulary ở khối 6 và Cambridge; Grammatical Range and Accuracy ở khối IELTS). Lỗi đỏ ngữ pháp = **thiếu thành phần câu**, **sai cấu trúc câu**, **sai trật tự từ**, **trả lời sai thì mà đề bài đã ấn định**, và **thừa/thiếu giới từ làm hỏng cụm** (chỉ ở khối 8–9 — khối 6–7 lỗi này là lỗi vàng nên không tính); các lỗi đỏ khác (dùng từ, từ loại, chêm tiếng Việt, không nghe rõ, lạc ý) vẫn tô đỏ và vẫn nhân ba ở checkpoint đếm lỗi, nhưng không tính vào trần này. Trần do **hệ thống** áp sau khi nhận checkpoint, lấy giá trị nhỏ hơn giữa điểm checkpoint và 60% — chỉ cần tô đúng loại lỗi, không tự hạ checkpoint vì trần. Bài viết đếm trên bài viết; bài nói đếm trên transcript bài nói.

### Quy tắc tô màu

1. Mọi lỗi đã đếm để trừ điểm đều phải được tô.
2. Không tô lỗi không được đếm. Xanh chỉ cho điểm mạnh thực sự vượt mức cơ bản của khối.
3. Từ phát âm sai trong transcript bài nói phải được tô bằng tag phát âm.


# GV: cổng chặn


## §2. Cổng chặn

|Cổng|Kích hoạt khi|Hậu quả|
|-|-|-|
|**C1 — Lạc đề / vô nghĩa**|SHORT: không trả lời câu hỏi. PICTURE: **phần lớn bài** không liên quan tới mô tả ảnh gửi kèm. Cả hai dạng: nói đùa, ghép từ không tạo thông điệp|**GV trần 20%**|
|**C3 — Quá ngắn**|SHORT: <15 từ tiếng Anh nhận ra được. PICTURE: <30 từ|**GV trần 40%**. SHORT <5 từ / PICTURE <12 từ → **0%**|

Tiếng Việt chêm vào được tính trong G5 (không trừ riêng).


# GV: checkpoint


## §3. Checkpoint GV — mỗi ô 1 / 0,5 / 0

> - **Liệt kê rồi mới đếm** (từ nội dung, lỗi, động từ, câu phức); số điểm phải khớp số phần tử trong danh sách.
> - **Checkpoint tỷ lệ** theo quy tắc chung §B.8 (<3 trường hợp → tối đa 0,5). **Nhưng nếu ô ngưỡng dưới đây quy định mức thấp hơn cho trường hợp ít dữ liệu thì áp ô của khối** — ví dụ G1 "<3 động từ có chủ ngữ → **0**", không phải 0,5.
> - **Mẫu số chia động từ** chỉ gồm động từ chính **có chủ ngữ rõ ràng**. Động từ làm chủ ngữ/bổ ngữ sai dạng ("study with friends is better") là lỗi cấu trúc, tính ở G5, không vào mẫu số. **Câu thiếu hẳn động từ** ("it hot", "I tired") không vào mẫu số: lỗi này đã tính 1 lần (lỗi đỏ) ở G5. Vế thiếu động từ cũng **không** phải mệnh đề đủ chủ–vị: "…because it hot" **không** tính ở G3.

|#|Checkpoint|1|0,5|0|
|-|-|-|-|-|
|G1|Tỷ lệ động từ chính có chủ ngữ chia đúng thì và dạng theo ngữ cảnh. **Mẫu số chỉ gồm động từ có chủ ngữ rõ ràng**: câu thiếu hẳn chủ ngữ ("Behind them have many tree", "Play ball") **không vào mẫu số** — lỗi đó đã tính một lần ở G5|≥85% **và** ≥3 động từ có chủ ngữ|60–84% (với ≥3 động từ)|<60%, **hoặc chỉ có 0–2 động từ có chủ ngữ — kể cả khi chia đúng hết (→ 0, không phải 0,5)**|
|G2|Tỷ lệ câu không có lỗi GV nào trên tổng số câu. **Mẫu số gồm MỌI câu và cụm**, kể cả câu một từ ("No.", "Yes.") và cụm không có động từ — bỏ sót chúng làm tỷ lệ cao lên sai. **Câu chỉ có lỗi VÀNG (hoà hợp chủ–vị, mạo từ, số ít/nhiều, lặp từ) vẫn tính là câu không lỗi ở G2** — lỗi vàng đã trừ ở G1/G5, không trừ lần ba (dữ liệu thật khối 7, 23/10: "it help me… play sport make me" GV thầy cô 90–95, hệ thống 40–70). **Bài NÓI: thêm/bớt -s/-ed ở ĐỘNG TỪ là lỗi chia động từ (G1), không phải lỗi phát âm**|≥70%|40–69%|<40%|
|G3|Số câu phức/ghép đúng (mệnh đề với *because / when / if / that / who / although / so / but*, hai vế đủ chủ–vị). **Lược *that* vẫn tính**: "I think (that) they are happy", "I know (that) she is nice" = 1 câu phức|≥2|1|0|
|G4|Số từ nội dung tiếng Anh khác nhau, đúng chủ đề (không tính từ lặp, từ không nhận ra). Từ lấy lại từ câu hỏi **VẪN tính** khi nằm trong câu trả lời của học sinh — dùng lại chủ đề/khung thời gian của đề ("with my family", "at the weekend") là cách trả lời tự nhiên, không phải nghèo từ. Chỉ không tính khi học sinh **chép nguyên câu hỏi** thay cho câu trả lời|≥10|6–9|≤5|
|G5|Tổng số lỗi ngữ pháp + dùng từ + cụm tiếng Việt chêm vào (lỗi đỏ tính 3, lỗi vàng tính 1)|0–1|2–3|≥4|


**Ngoại lệ dạng SHORT — câu trả lời ngắn nhưng đúng, đủ ý (28/10/2026, phản hồi học sinh: "No, I don't. I usually study at my table with books and notes instead of using a computer" bị 50%).** Chỉ áp khi **đồng thời**: (a) dạng **SHORT**; (b) bài **≥15 từ tiếng Anh nhận ra được** (không kích hoạt C3); (c) **không có lỗi đỏ**, G5 ở mức 1 (0–1 điểm lỗi); (d) trả lời đúng ý câu hỏi (không kích hoạt C1). Khi đủ bốn điều kiện, **không phạt vì bài ngắn**:
- **G1:** chỉ có 1–2 động từ có chủ ngữ nhưng chia đúng hết → **1** (thay vì 0 của quy tắc "<3 động từ"). Từ 3 động từ trở lên giữ quy tắc thường.
- **G3:** chưa có câu phức/ghép nào → vẫn **1** (câu đơn đúng, đủ ý không bị phạt vì thiếu câu phức).
- **G4:** từ **6** từ nội dung khác nhau trở lên → **1** (thay vì cần ≥10).
G2 và G5 giữ nguyên. Ngoại lệ **không** áp cho PICTURE, và **không** áp cho bài có lỗi đỏ, quá ngắn (C3) hoặc lạc đề (C1). Dùng cho cả lượt chấm bài viết lẫn bài nói (nói trên transcript).

**Dạng PICTURE — không tính là sai thì:** tả ảnh bằng **hiện tại đơn** hay **hiện tại tiếp diễn** đều đúng ("Two children play ball" = "Two children are playing ball"). Chỉ tính sai thì khi dùng quá khứ hoặc tương lai cho cảnh đang diễn ra trong ảnh.



## §4. Bài neo — đề mẫu "What do you usually do after school?"

Chỉ dùng để kiểm tra chéo, **không chép vào đầu ra**. Vector = G1→G5. Neo ghi theo transcript bài nói; từ viết sai trong neo ("hôm", "wis") là lỗi phát âm, không phải lỗi GV.

**Neo 100% — GV [1,1,1,1,1]**
> After school I usually go home and have a snack. Then I do my homework because my mom wants me to finish it early. If I have free time, I play badminton with my neighbour, and sometimes we go to the park together.
- G1: 7 động từ đều đúng. G2: 3/3 câu không lỗi. G3: because, if, and-mệnh đề → ≥2. G4: >10 từ. G5: 0 lỗi.

**Neo 100% — câu trả lời ngắn đúng, đủ ý (ngoại lệ SHORT) — GV [1,1,1,1,1]** (đề "Do you often use computers for studying?")
> No, I don't. I usually study at my table with books and notes instead of using a computer
- ~18 từ → không C3; trả lời đúng ý → không C1; 0 lỗi → đủ điều kiện ngoại lệ. G1: chỉ 2 động từ có chủ ngữ (don't, study) đều đúng → **1** theo ngoại lệ. G2: 2/2 câu không lỗi (thiếu dấu chấm cuối không phải lỗi). G3: 0 câu phức → **1** theo ngoại lệ ("instead of using" là cụm gerund). G4: study, table, books, notes, use, computer = 6 → **1** theo ngoại lệ. G5: 0 lỗi → 1.
- Bài này **không được** rơi xuống 50% chỉ vì ít động từ, không có câu phức và 6 từ nội dung.

**Neo 60% — GV [0.5,0.5,0.5,1,0.5]**
> After school I go hôm. Um I eat um cake and watch TV. Then I do homework, bicause my teacher give (...4s) many homework. Sometime I I play game wis my bra-dơ.
- G1: go, eat, watch, do, play đúng; "teacher give" sai → 5/6 = 83% → 0,5.
- G2: câu 1, câu 2 không lỗi GV; câu 3 ("give", "many homework"), câu 4 ("Sometime") có lỗi → 2/4 = 50% → 0,5.
- G3: chỉ "because my teacher give…" (vế "and watch TV" không có chủ ngữ riêng) → 1 → 0,5. G4: go, home, eat, cake, watch, TV, homework, teacher, give, play, game, brother → 1.
- G5: "give", "many homework", "Sometime" = 3 → 0,5.

**Neo 20% — GV [0,0,0,0.5,0.5]**
> Um (...3s) after school I go hôm. Um I ăn cơm. (...5s) Watch ti-vi. Um play phôn.
- C3: ~10 từ tiếng Anh → trần 40%. G1: chỉ 1 động từ tiếng Anh có chủ ngữ (go) → <3 → 0. G2: 1/4 câu không lỗi → 25% → 0. G3: 0. G4: go, home, watch, TV, play, phone = 6 → 0,5 (không tính "after school" của câu hỏi). G5: "ăn cơm", "Watch TV" thiếu chủ ngữ, "play phone" thiếu chủ ngữ = 3 → 0,5.

**Neo 0%:** trống, chỉ tiếng Việt, hoặc <5 từ tiếng Anh nhận ra được.

