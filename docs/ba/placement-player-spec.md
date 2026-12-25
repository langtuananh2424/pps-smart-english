# Đặc tả: Màn làm bài kiểm tra đầu vào theo Part (D-261)

Ngày 2026-12-25. Trạng thái: chủ dự án đã duyệt mockup bản 2 và đặc tả này; đợt 1 đang làm (#236).
Mã yêu cầu: FR-TEST-01, FR-ADM-06 (soạn đề), NFR-USAB-02. Thay D-87, sửa D-253 mục 2 (phần chặn bố cục). Lệch PRD/SRS thì PRD/SRS đúng.
Mockup: https://claude.ai/artifact/J8G1tdk9S5Lw8ienun2wDj (riêng tư, chủ dự án mở được).

## 1. Vì sao

Giáo viên dùng thử và góp ý:

1. Bài nghe điền từ phải có bảng hoặc phiếu, nằm trên một trang.
2. Ghi rõ đâu là Listening, đâu là Reading.
3. Câu hỏi Reading để chung một trang như đề thi, không mỗi câu một trang.
4. Bài đọc trình bày xấu (các Text ngắn dồn thành một khối, tách khỏi câu hỏi).

Nguyên nhân: màn đầu vào (`placement/Session.tsx`) dựng tạm theo D-87, mỗi trang một câu, không vẽ bố cục nhóm, nên máy chủ chặn xuất bản đề có bảng, phiếu (`placement_group_unsupported`).

**Đạt khi:** giáo viên soạn được đề có phiếu, bảng, đoạn ngắn rồi xuất bản; người làm thấy tên kỹ năng ở mọi Part và làm hết câu của một Part trên một trang, ở cả máy tính và điện thoại.

**Không làm:** đổi cách tính giờ, số lần làm lại, chấm điểm, quy đổi band/trình độ; gợi ý của Cam trong lúc làm; tra từ; Writing, Speaking; app Flutter; đổi giao diện khung thi IELTS và màn bài tập.

## 2. Cách làm đã cân nhắc

| Cách | Được | Mất |
|---|---|---|
| **A. Màn đầu vào riêng, ghép từ các phần của khung IELTS** (chọn) | Dùng lại chia Part, bố cục, ô số câu, audio; giữ luồng khách, lưu bài khi mất mạng của đầu vào | Có một khung ngoài riêng phải bảo trì |
| B. Mở đề đầu vào bằng nguyên khung thi IELTS (`ExamSession`) | Ít giao diện mới | Khung này gắn với lượt làm của bộ bài (nháp, nộp, tạm dừng, chấm từng câu), không có khách, chỉ có một kỹ năng mỗi bộ |
| C. Chỉ thêm bố cục vào màn một câu một trang | Nhanh nhất | Không đáp ứng góp ý 2, 3 |

Chủ dự án duyệt hướng A qua đề xuất dùng lại khung IELTS và mockup.

## 3. Người làm bài thấy gì

Tác nhân: khách và học viên. Luồng trước (chọn dạng, chọn đề) và sau (kết quả) giữ nguyên D-254, D-255.

### 3.1. Chia Part

- Part là nhóm câu cấp trên (D-182, D-220), dùng lại `buildParts`. Câu không thuộc nhóm nào gom thành một Part cho mỗi kỹ năng.
- Thứ tự: theo kỹ năng xuất hiện trước, trong mỗi kỹ năng theo thứ tự nhóm. Số Part đếm lại từ 1 ở mỗi kỹ năng; số câu chạy liên tục cả đề theo thứ tự hiển thị này.
- Đầu trang: "Listening Part 1", "Câu 1–10". Ba kỹ năng, mỗi kỹ năng một màu nền: Listening cam, Reading xanh dương, Grammar tím *(màu Grammar do bên kỹ thuật chọn, mockup chưa có)*.
- Đề cũ có Part lẫn nhiều kỹ năng: tách thành từng Part theo kỹ năng khi hiển thị, không mất câu.

### 3.2. Nội dung một Part

- Mọi câu của Part trên một trang cuộn. Hướng dẫn của Part và của từng nhóm hiện trên câu của nó.
- **Có audio:** thanh audio cố định trên đầu vùng làm bài, dùng `GroupAudio` hiện có (nghe tự do, ±5 giây, tốc độ). Đổi Part thì dừng audio.
- **Phiếu, bảng:** vẽ trên nền bìa kẹp. Mỗi ô trống có số câu. Ô bảng xuống dòng được; dòng bắt đầu bằng `- ` thành gạch đầu dòng.
- **Bảng trên điện thoại** (khung hẹp hơn 720 px): mặc định mỗi hàng thành một thẻ (cột đầu là tên thẻ, các cột sau là nhãn và nội dung); có nút đổi "Xem dạng bảng" / "Xem dạng thẻ". Đổi qua lại không mất chữ đã gõ.
- **Đoạn ngắn:** mỗi Text một khung kiểu quảng cáo, tin nhắn, biển báo hoặc thường, đặt cạnh câu hỏi của nó; điện thoại thì đặt ngay trên.
- **Bài đọc dài:** máy tính hai cột, mỗi cột cuộn riêng. Điện thoại: bài đọc ở trên, khung câu hỏi ở dưới, mở sẵn khoảng nửa màn hình, kéo hoặc bấm tay nắm để đổi cỡ, cuộn được mọi câu.
- Nút sang Part tiếp theo ("Sang Reading Part 1", ở Part cuối là "Xem lại và nộp") nằm cố định ở thanh dưới, không nằm trong vùng làm bài (chủ dự án yêu cầu 2026-12-25). Điện thoại ghi ngắn "Tiếp" / "Xem lại", nút đánh dấu chỉ có biểu tượng.

### 3.3. Thao tác

- **Enter** trong ô điền sang ô kế tiếp của Part; ô cuối thì chuyển tới nút sang Part. Không tính Enter khi đang gõ dấu (IME).
- **Câu đang làm** tô số ở cả bài và thanh dưới. Phím tắt chọn đáp án hiện có (A–D, 1–9, Space) áp dụng cho câu đang làm; ← → chuyển câu, qua được Part khác.
- **Thanh dưới:** các Part kèm mức đã làm, Part đang mở hiện số câu; bấm số thì cuộn tới câu. Nút "Đánh dấu" / "Bỏ dấu" cho câu đang làm.
- **Chuyển kỹ năng lần đầu:** thẻ có Cam, tên kỹ năng, số part, số câu, nhắc đồng hồ vẫn chạy và vẫn quay lại được. Mỗi kỹ năng hiện một lần trong lượt.
- **Nộp bài:** mở bảng xem lại theo kỹ năng: câu đã làm, chưa làm, đang đánh dấu; bấm số để về câu đó. Còn câu trống thì nút chính là "Làm câu N", nút phụ "Vẫn nộp". Hết giờ thì tự nộp ngay như hiện tại, không qua bảng này.
- **Tô màu** *(đợt 2)*: bôi đen chữ trong bài đọc dài, bấm "Tô màu"; bấm chỗ đã tô để xóa. Chỉ một màu.
- **Kéo thanh giữa và nút A+** *(đợt 2)*: chỉ ở máy tính; cột bài đọc 28–68%, cỡ chữ ba mức. Thanh giữa chỉnh được bằng phím ← → khi đang focus.

### 3.4. Lưu và lỗi

- Câu trả lời: giữ nguyên D-89 (lưu trên máy ngay, đồng bộ nháp). Mất mạng, hết giờ, nộp ở tab khác, lỗi nộp: giữ hành vi và câu báo hiện có.
- Đánh dấu, chỗ tô, Part đang mở, kỹ năng đã giới thiệu: chỉ lưu trên máy theo lượt, không gửi máy chủ, xóa cùng lúc với bài đã nộp. Tải lại trang thì còn; đổi máy thì mất.
- Chỗ tô lưu bằng đoạn và vị trí ký tự, không lưu HTML vào `localStorage`. Vị trí không còn khớp thì bỏ chỗ tô đó.
- Lượt đang dở từ trước bản cập nhật: bản lưu trên máy thiếu `layout` vẫn mở được như đề không bố cục.
- Giảm chuyển động: tắt mọi hiệu ứng. Thao tác được hết bằng bàn phím; nền màu và chữ đạt tương phản 4,5:1.

## 4. Dữ liệu và máy chủ

Không đổi bảng, không cần migration.

1. **API bắt đầu lượt** (`POST` tạo lượt, `Started.groups[]`): thêm `layout` (có thể vắng). Dựng bằng `LayoutRenderer` như bộ bài thường; bố cục không chứa đáp án. `QuestionGroupReader.Group` thêm trường tương ứng, module đầu vào vẫn chỉ đọc qua interface (D-251).
2. **Bỏ chặn bố cục khi xuất bản**, chỉ còn chặn video: đổi `withVideoOrLayout` thành kiểm video, sửa hai câu báo của `placement_group_unsupported`.
3. **Chặn thêm khi xuất bản:** một Part có câu thuộc nhiều kỹ năng thì báo tên Part. Ô trống trong bố cục chưa có câu còn hiệu lực gắn vào thì cũng chặn, báo rõ nhóm và tên ô (chủ dự án chọn 2026-12-25: "Chặn xuất bản"). Đề đang xuất bản không bị hạ; hiển thị theo 3.1.
4. **Kiểu bố cục mới `CARD`** cho đoạn ngắn: `{ kind: "CARD", style: "AD" | "MESSAGE" | "SIGN" | "PLAIN", title?, html }`. Không có chỗ trống, không gắn slot; `html` qua cùng bộ lọc với bài đọc, tối đa như `TEXT`. Mỗi Text là một nhóm con của Part, nên không phải nới luật "nhóm con không mang bài đọc" (D-182). Nhập JSON dùng chung luật.
5. **Phiếu nhiều ô trên một dòng:** `value` của dòng `FORM` được chứa `{slot}`, ví dụ `Wants to be close to {q6}`. Vẫn cấm có cả `slot` và `value`. `LayoutIndex` đọc thêm chỗ trống trong `value`. Dữ liệu cũ không đổi.
6. **Ô bảng:** máy chủ đã giữ ký tự xuống dòng, chỉ sửa cách hiển thị và ô nhập ở CMS.
7. **Ảnh trong bố cục** dùng link ký có hạn: link phải sống hết thời gian còn lại của lượt cộng 5 phút như audio (D-253), vì Part sau có thể mở sau 30 phút. Áp dụng cả ảnh của câu và bài đọc trong đề đầu vào.

Phân quyền, giới hạn tần suất, token của khách: không đổi. Script audio và đáp án vẫn không bao giờ có trong phản hồi; có test cho `layout`.

## 5. CMS

- Ô bảng nhập nhiều dòng; gợi ý ngắn: "Đầu dòng gõ - để tạo gạch đầu dòng".
- Bố cục có thêm "Đoạn ngắn" với ô chọn kiểu: Quảng cáo, Tin nhắn, Biển báo, Thường.
- Ô giá trị của phiếu nhận `{q6}` như ô bảng.
- "Xem cả bài" (D-215) hiện đúng `CARD`, gạch đầu dòng và phiếu nhiều ô.
- `CARD` hiện được ở mọi nơi vẽ bố cục đầu nhóm (`LayoutHead`): đầu vào, khung IELTS, màn bài tập. Nền bìa kẹp chỉ có ở màn đầu vào.

## 6. Soạn lại đề đã nhập

Không tự chuyển đổi. Phòng Đào tạo hoặc giáo viên soạn lại trong CMS:

- "Good Moves": một nhóm `FORM`, 10 câu `GAP_FILL`, mỗi ô một câu.
- Các Text ngắn: một Part, mỗi Text một nhóm con `CARD` kèm câu của nó.

Đang là một câu nhiều ô mà tách thành 10 câu thì **tổng số câu và % của kỹ năng thay đổi**; cần xem lại bảng quy đổi của đề đó. Lượt đã nộp giữ kết quả cũ. Chưa xem được dữ liệu staging nên chưa biết số bài phải soạn lại.

## 7. Chia đợt và kiểm thử

| Đợt | Nội dung |
|---|---|
| 1a | Máy chủ: mục 4; CMS: mục 5 |
| 1b | Màn làm bài: 3.1, 3.2, 3.3 (trừ tô màu, kéo cột, A+), 3.4 |
| 2 | Tô màu, kéo cột, A+ |

1a lên trước hoặc cùng 1b. Không xuất bản đề có bố cục trước khi 1b chạy, vì màn cũ không vẽ được; hai đợt vào cùng một lần deploy.

Kiểm thử bắt buộc:

- Máy chủ: đề có `TABLE`, `FORM`, `CARD` xuất bản được; có video thì chặn; Part lẫn kỹ năng thì chặn; `layout` trả ra không có đáp án, script; `CARD` lọc HTML độc hại; hai `{slot}` trùng trong phiếu bị chặn; chấm điểm không đổi.
- Web: chia Part và đánh số (có nhóm, không nhóm, lẫn kỹ năng); Enter sang ô; đổi bảng/thẻ không mất chữ; bảng xem lại; đánh dấu còn sau khi tải lại; mở lượt cũ thiếu `layout`; hết giờ khi bảng xem lại đang mở.
- Playwright: làm trọn một đề Nghe và Đọc ở 1366 px và 390 px, gồm mất mạng giữa chừng.
- Giáo viên xem trên staging trước khi coi là xong.

## 8. Để người làm tự quyết

Tên component, cách chia file (dưới 700 dòng), cách kéo khung câu hỏi, khoảng cách và sắc độ cụ thể, miễn giữ đúng mockup và token màu hiện có.
