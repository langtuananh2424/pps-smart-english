# Bản nháp sửa PRD/SRS: phần học linh hoạt và khóa mở kèm

Ngày: 2026-12-17 · Trạng thái: **đã áp dụng vào PRD v1.1 và SRS v1.14 ngày 2026-12-17** (chủ dự án cho phép) · Căn cứ: D-226..D-229 (`decisions.md`).

File này giữ lại để truy vết; nguồn yêu cầu là `docs/PRD.md` và `docs/SRS.md`. Trong mỗi mục: "Thay" là đổi câu đang có, "Thêm" là viết nối vào cuối mục, phần không nhắc tới giữ nguyên.

## 1. Tóm tắt thay đổi

| Việc | Mã yêu cầu | Thay đổi với học viên |
|---|---|---|
| Phần học | FR-LMS-01, 03, 04, **FR-LMS-06 (mới)** | Unit chia thành Từ vựng, Ngữ pháp, Nghe, Đọc, Viết, Nói; video, tài liệu và bài tập xen kẽ theo thứ tự người soạn đặt |
| Thẻ từ | **FR-LMS-07 (mới)** | Học từ bằng thẻ lật ngay trong unit |
| Khóa mở kèm | FR-COM-01, 03, 07, FR-AI-04, **FR-COM-08 (mới)** | Mua một khóa được mở thêm khóa khác hoặc chọn khóa tặng |
| Danh mục khóa | FR-LMS-01, FR-ADM-01 | Lọc khóa Toàn diện, Theo kỹ năng, Bổ trợ |
| Gợi ý theo kỹ năng yếu | FR-GOAL-03 | Được gợi ý khóa luyện kỹ năng còn yếu |

## 2. PRD v1.1

### 2.1. Mục 1, thêm dòng cập nhật

> **Cập nhật v1.1 (2026-12-17):** Unit chia thành phần học linh hoạt, có thẻ từ; gói bán được mở kèm khóa khác; thêm danh mục khóa và gợi ý theo kỹ năng yếu (D-226..D-229, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.14.

### 2.2. Mục 2.2 "Sản phẩm bán" và FR-COM-01

Thay ở cả hai chỗ: "Không bán combo, không hoàn tiền."

> Không bán combo tự ghép; một gói bán khóa được mở kèm khóa khác (FR-COM-08). Không hoàn tiền.

### 2.3. Mục 4.2, luồng học hằng ngày

Thay đoạn từ "Chọn Topic" đến "Video phản xạ Speaking)":

> Chọn Topic (Consumerism, Environment, Daily Life...) -> Học lần lượt các phần của unit, ví dụ Từ vựng -> Ngữ pháp -> Nghe -> Đọc -> Viết -> Nói. Mỗi phần có thể gồm video, bài học theo bước, thẻ từ và bài tập; unit có thể bỏ bớt phần

### 2.4. "Tài khoản Khóa học (Paid/Premium)"

Thêm:

> Khóa mở kèm được mở nội dung nhưng không có ví lượt riêng (FR-COM-08).

### 2.5. FR-GOAL-03

Thay "hệ thống đề xuất khóa học lẻ theo lộ trình; không đề xuất combo":

> hệ thống đề xuất khóa theo lộ trình, và đề xuất thêm khóa luyện cho kỹ năng còn yếu

### 2.6. FR-LMS-01

Thay "Level -> Topic -> Bài giảng":

> Level -> Topic -> Phần học -> các mục (bài giảng, thẻ từ, bài tập)

Thêm:

> Khóa được xếp theo danh mục, ví dụ Toàn diện, Theo kỹ năng, Bổ trợ.

### 2.7. Yêu cầu mới

> **FR-LMS-06 (Phần học linh hoạt):** Unit chia thành các phần do người soạn đặt tên, theo kỹ năng (Từ vựng, Ngữ pháp, Nghe, Đọc, Viết, Nói) hoặc theo sách (Lesson 1, Lesson 2...); mọi khóa dùng chung một cấu trúc. Người soạn chọn phần nào có, sắp thứ tự và xen kẽ video, bài học theo bước, thẻ từ, bài tập trong từng phần. Không có cấu trúc bắt buộc: khóa toàn diện dùng nhiều phần, khóa luyện đọc có thể chỉ gồm Từ vựng và Đọc.
>
> **FR-LMS-07 (Thẻ từ):** Học viên học từ của unit bằng thẻ lật có từ loại, phiên âm, âm thanh, nghĩa và ví dụ, rồi làm bài tập từ vựng.
>
> **FR-COM-08 (Khóa mở kèm):** Admin cài khóa mở kèm cho từng gói bán: loại mở sẵn (mua khóa cha được mở các khóa con) và loại học viên chọn (tặng kèm). Khóa mở kèm có hạn bằng khóa chính và dùng chung lượt hằng tuần của khóa chính.

### 2.8. FR-AI-04, ý về ví lượt

Thay "Mỗi khóa đã mua còn hạn có ví lượt AI riêng":

> Mỗi khóa mua riêng còn hạn có ví lượt AI riêng, khóa mở kèm dùng ví của khóa chính

### 2.9. FR-COM-03 và FR-COM-07

FR-COM-03, thêm: "Khóa mở kèm được mở cùng lúc (FR-COM-08)."

FR-COM-07, thêm: "Admin cài được khóa mở kèm của từng gói."

### 2.10. Bảng câu hỏi, dòng 4 "Mô hình đóng gói & Giá bán"

Thay "không combo":

> không combo tự ghép, được mở kèm khóa (D-227)

## 3. SRS v1.14

### 3.1. Lịch sử thay đổi

> | v1.14 | (2026-12-17) | D-226..D-229 (chủ dự án cho phép): thêm FR-LMS-06 Phần học linh hoạt, FR-LMS-07 Thẻ từ, FR-COM-08 Khóa mở kèm; sửa FR-GOAL-03, FR-LMS-01, 03, 04, FR-AI-04, FR-COM-01, 03, 07, FR-ADM-01. Phần chưa chốt: BQ-23, BQ-24, BQ-25. |

### 3.2. Mục 1 "Sản phẩm bán" và FR-GOAL-03

Mục 1 "Sản phẩm bán": sửa câu về combo giống 2.2.

FR-GOAL-03:

Thay "Gợi ý khóa đơn lẻ": "Gợi ý khóa". Thay "Không gợi ý combo.":

> **Gợi ý theo kỹ năng yếu:** kỹ năng có band thấp hơn band tổng từ một mức cấu hình được thì gợi ý thêm khóa luyện kỹ năng đó có dải band chứa band của kỹ năng; không có thì gợi ý khóa toàn diện có dải band đó. Kỹ năng không có trong kiểm tra đầu vào (Viết, Nói) thì dựa vào "kỹ năng muốn cải thiện" của FR-GOAL-01 và band tổng. Mỗi gợi ý nêu lý do. Không còn khóa phù hợp thì chỉ hiện gợi ý theo band tổng.

### 3.3. FR-LMS-01

Thay phần cây nội dung:

> `Course` -> `Level` -> `Topic` -> **phần học** -> các mục: `Lesson` (giữ các loại đang có), thẻ từ, bộ bài tập

Thêm:

> Mỗi khóa thuộc một danh mục (ví dụ Toàn diện, Theo kỹ năng, Bổ trợ) do admin quản lý, độc lập với chương trình và loại khóa; trang Khóa học lọc được theo danh mục (D-228).

### 3.4. FR-LMS-03 và FR-LMS-04

FR-LMS-03, thêm:

> Quy tắc % thời lượng chỉ áp dụng cho bài giảng có video. Bài học theo bước: BQ-23. Thẻ từ: BQ-24.

FR-LMS-04, thay định nghĩa xong unit trước:

> **xong unit trước** = mọi bài giảng của unit đạt hoàn thành (FR-LMS-03) và đã nộp mọi bài tập sẵn của unit, không cần điểm tối thiểu; unit không có loại mục nào thì không xét loại đó. Thẻ từ có tính hay không: BQ-24. Học tuần tự chỉ khóa giữa các unit, không khóa giữa các phần học trong một unit

### 3.5. FR-LMS-06, dòng mới

> | **FR-LMS-06** | Phần học linh hoạt | **Tác nhân:** học viên; người soạn nội dung có quyền. Topic gồm các phần học có thứ tự. Mỗi phần có tên do người soạn đặt (ví dụ "Từ vựng", "Lesson 1"), kỹ năng không bắt buộc (Từ vựng, Ngữ pháp, Nghe, Đọc, Viết, Nói; để trống khi phần gồm nhiều kỹ năng) và các mục có thứ tự chung: video, bài học theo bước (FR-LMS-05), thẻ từ (FR-LMS-07), bộ bài tập. Không loại nào bắt buộc; một kỹ năng dùng được nhiều phần; một unit trộn được phần theo kỹ năng và phần theo sách. **Luồng học:** lộ trình hiện phần học rồi tới các mục đúng thứ tự người soạn đặt; xong một mục thì có nút sang mục kế tiếp, kể cả khi mục kế tiếp là bài tập. **Luồng soạn:** thêm, đổi tên, sắp thứ tự, nhân bản, xóa phần; thêm mục, sắp thứ tự, chuyển mục sang phần khác; có mẫu dựng sẵn để tạo nhanh (Toàn diện, Theo sách, Luyện một kỹ năng), mẫu chỉ là gợi ý, sửa được hết. **Nội dung cũ:** unit chưa chia phần hiện như trước, không mất tiến độ. **Lỗi:** phần chưa có mục nào đã xuất bản thì học viên không thấy; xóa phần còn mục thì phải chuyển mục đi trước; hai người cùng sắp thứ tự thì người lưu sau được báo tải lại. |

### 3.6. FR-LMS-07, dòng mới

> | **FR-LMS-07** | Thẻ từ | Bộ thẻ từ là một mục của phần học. Mặt trước: từ, từ loại, phiên âm, nút nghe; mặt sau: nghĩa, ví dụ. Thẻ phải có nghĩa mới xuất bản được. Học viên lật thẻ, chọn "Chưa nhớ" hoặc "Nhớ rồi"; thẻ chưa nhớ quay lại cuối lượt. Không chấm điểm, không trừ lượt. **Lỗi:** không có âm thanh thì ẩn nút nghe; thoát giữa chừng thì giữ phần đã học. Lịch ôn lặp lại ngắt quãng và sổ từ cá nhân chưa thuộc yêu cầu này. Nguồn từ, điều kiện hoàn thành: BQ-24. |

### 3.7. FR-AI-04

Thay "Mỗi khóa còn hạn có một ví tuần lượt AI":

> Mỗi khóa mua riêng hoặc được cấp riêng còn hạn có một ví tuần lượt AI

Thêm sau câu "Tác vụ AI phát sinh trong khóa nào...":

> Tác vụ phát sinh trong khóa mở kèm (FR-COM-08) trừ ví tuần của khóa chính. Nếu học viên cũng sở hữu riêng khóa đó còn hạn thì trừ ví của chính khóa đó.

### 3.8. FR-COM-01, FR-COM-03, FR-COM-07

FR-COM-01, thay "Không bán combo.":

> Không bán combo tự ghép; gói bán được mở kèm khóa khác (FR-COM-08).

FR-COM-03, thêm:

> Khóa mở sẵn kèm theo được cấp trong cùng giao dịch, không tạo ví riêng (FR-COM-08).

FR-COM-07, thêm:

> Người có quyền cài khóa mở kèm cho từng gói. Đổi danh sách không ảnh hưởng đơn đã tạo.

### 3.9. FR-COM-08, dòng mới

> | **FR-COM-08** | Khóa mở kèm | **Tác nhân:** admin, học viên. Mỗi gói bán có một khóa chính và có thể có khóa mở kèm thuộc hai loại: **mở sẵn** (cấp hết khi thanh toán xong) và **học viên chọn** (chọn tối đa N khóa trong danh sách, N cấu hình theo gói). Trang gói bán và đơn hàng ghi rõ các khóa được mở kèm. **Thời hạn:** bằng hạn của khóa chính; gia hạn khóa chính thì khóa mở kèm gia hạn theo; không bao giờ rút ngắn hạn đang có. **Lượt:** dùng ví khóa chính (FR-AI-04). Đơn hàng lưu danh sách khóa mở kèm tại lúc mua. **Lỗi:** webhook gửi lại không cấp trùng; chọn khóa ngoài danh sách hoặc quá số lượng thì máy chủ từ chối; khóa mở kèm đã ngừng bán thì người đã mua vẫn học tới hết hạn. Trường hợp riêng (bài thi, khóa có lớp, người mua trước, chọn sau, link kích hoạt): BQ-25. |

### 3.10. FR-ADM-01

Thêm:

> Quản lý danh mục khóa, phần học và thứ tự các mục (FR-LMS-06).

### 3.11. Dữ liệu

Tên bảng là đề xuất, chốt khi thiết kế:

> `course_categories`: danh mục khóa. `topic_sections`: phần học. `section_items`: thứ tự chung của bài giảng, thẻ từ, bộ bài tập trong phần. `vocab_decks`, `vocab_cards`: thẻ từ. `product_included_courses`: khóa mở kèm của gói bán. Bản ghi ghi danh theo khóa (D-25) thêm khóa chính, dùng cho khóa mở kèm.

### 3.12. Bảng ưu tiên, thêm dòng

> | Phân hệ 3 | Phần học, Thẻ từ | FR-LMS-06, 07 | Chờ chủ dự án xếp | Chờ chủ dự án xếp |
>
> | Phân hệ 6 | Khóa mở kèm | FR-COM-08 | Chờ chủ dự án xếp | Chờ chủ dự án xếp |

## 4. Điểm bên kỹ thuật tự đề xuất, đã duyệt cùng bản nháp

Các điểm này không có trong yêu cầu ban đầu, được duyệt khi chủ dự án cho phép áp dụng:

1. Nghe đứng sau Ngữ pháp, trước Đọc. Thứ tự này chỉ là mẫu, sửa được.
2. Học tuần tự khóa giữa các unit, không khóa giữa các phần trong một unit.
3. Thẻ từ có hai nút "Chưa nhớ", "Nhớ rồi"; chưa làm lịch ôn ngắt quãng.
4. Học viên sở hữu riêng một khóa thì khóa đó vẫn dùng ví của nó, dù cũng được mở kèm từ khóa khác.
5. Gia hạn khóa chính thì khóa mở kèm gia hạn theo.
6. Band kỹ năng thấp hơn band tổng bao nhiêu thì gọi là yếu: để cấu hình, Phòng Đào tạo đặt.

## 5. Ảnh hưởng tới quyết định cũ

- **D-03** (không combo): sửa bởi D-227.
- **D-05** (ví lượt theo khóa): giữ cho khóa mua riêng, khóa mở kèm dùng ví khóa chính.
- **D-10** (phải mua khóa mới được thi): chưa rõ với khóa mở kèm, chờ BQ-25.
- **D-187** (đề Luyện tập tách khỏi bài giảng): giữ, trừ khi BQ-24 chọn khác.
- **D-214** (Sách = Level, Unit = Topic, Lesson = Bài giảng, ưu tiên khóa có lớp): không đổi dữ liệu; mỗi Lesson của sách là một phần học, bài giảng và Homework của Lesson là các mục trong phần đó (D-226). Mức ưu tiên của D-214 giữ nguyên.
