# Ưu tiên và tiến độ

Cập nhật lần cuối: 2026-11-19 · Người cập nhật: chủ dự án · Lịch mới theo D-126 (hoàn thiện web trong khoảng 1 tháng)

## 1. Định nghĩa mức ưu tiên

| Mức | Nghĩa | Khi trễ |
|---|---|---|
| **P0** | Không có thì không ra mắt được | Lùi ngày ra mắt |
| **P1** | Cần có lúc ra mắt | Cân nhắc lùi ngày hoặc hạ xuống P2 |
| **P2** | Nên có; ra mắt thiếu vẫn dùng được | Đưa sang bản cập nhật đầu sau ra mắt |
| **P3** | Làm cuối hoặc chờ quyết định bên ngoài | Không chặn ra mắt |

## 2. Bảng ưu tiên theo hạng mục

| # | Hạng mục | FR | Ưu tiên | Phụ thuộc / chặn bởi |
|---|---|---|---|---|
| 1 | Phân quyền hybrid + nhật ký thao tác | FR-ADM-04, 05 | P0 | Role Giáo viên, Trợ giảng, Quản lý đào tạo theo D-99, D-108, D-109 |
| 2 | Sản phẩm, giá, thời hạn cấu hình được | FR-COM-07, 01 | P0 | BQ-01; D-127 |
| 3 | Lượt AI theo tuần, theo khóa | FR-AI-04 | P0 | BQ-04 |
| 4 | CMS khóa, bài học, upload video, phụ đề | FR-ADM-01 | P0 | Q-29 (đường truyền video) |
| 5 | Ngân hàng câu hỏi 39 dạng + soạn, xem trước | FR-EX-04, FR-ADM-02 | P0 | Figma từng dạng (đã có) |
| 6 | Thời gian làm bài, tạm dừng / làm tiếp | FR-EX-06 | P0 | — |
| 7 | Q&A tư vấn + kiểm tra đầu vào + gợi ý khóa | FR-GOAL-01, 03, FR-TEST-01, 02 | P0 | BQ-06; đề đầu vào từ Phòng Đào tạo |
| 8 | Web học viên: đăng nhập, danh mục, học thử, bài giảng, bài tập, hồ sơ | nhiều | P0 | Figma các màn còn thiếu (hồ sơ, mua) |
| 9 | Công cụ nhân viên hỗ trợ | FR-SUP-03 | P0 | #1 |
| 10 | Khung app Flutter | NFR-MOB-01 | P0 | Q-13 |
| 11 | Đề thi, bảng quy đổi band (CMS) | FR-ADM-06 | P0 | — |
| 12 | IELTS Reading/Listening luyện tập + Cam gợi ý | FR-EX-05, FR-AI-06 | P1 | #5, #11 |
| 13 | Bài thi khóa (mô phỏng thi) | FR-EXAM-01..03 | P1 | #11, BQ-07 |
| 14 | IELTS Writing chấm band | FR-EX-05, FR-AI-02 | P1 | Rubric band |
| 15 | Chấm nói (dạng nói PPS, video phản xạ) | FR-AI-03 | P1 | Q-16, Q-17, Q-25 |
| 16 | Phụ đề song ngữ + popup từ vựng | FR-LMS-02 | P1 | Q-07 |
| 17 | Ticket + chat với nhân viên | FR-SUP-02 | P1 | #9, BQ-09 |
| 18 | Gói lượt AI mua thêm, gia hạn khóa | FR-COM-05, 06 | P1 | BQ-02, BQ-03 |
| 19 | Luyện thêm | FR-EX-07 | P1 | #5 |
| 20 | Import câu hỏi Excel | FR-ADM-02 | P1 | Mẫu file của Phòng Đào tạo |
| 21 | Streak, XP, thông báo trên web/app | FR-RET-01..03 | P1 | BE có |
| 22 | Dashboard báo cáo | FR-ADM-03 | P1 | BQ-12 |
| 23 | Load test, backup, giám sát | NFR-PERF-01, NFR-AVAIL | P1 | BQ-05, Q-23 |
| 24 | IELTS Speaking luyện tập và thi | FR-EX-05, FR-AI-03 | P2 | #15 |
| 25 | Chatbox Cam + FAQ | FR-SUP-01 | P2 | BQ-09 |
| 26 | Trợ lý AI (Cam) hỏi đáp học tập | FR-AI-07 | P2 | Figma mục 11 |
| 27 | Reading màn hình ngang trên mobile | FR-EX-05 | P2 | #12 |
| 28 | Phát âm từng từ trên thiết bị | FR-AI-05 | P3 | Q-32..Q-36 |
| 29 | Cổng thanh toán thật | FR-COM-02 | P3 | D-18 (Kế toán) |
| 30 | Lớp học: tạo lớp, chờ xếp, xếp/chuyển/rút, phân công giáo viên | FR-CLS-01..04 | P1 | #14 (role, quyền theo lớp) |
| 31 | Buổi học và điểm danh | FR-SES-01..04 | P1 | hạng mục 30 |
| 32 | Giao bài, nộp bài, điểm và nhận xét | FR-ASG-01..04 | P1 | hạng mục 30, BQ-19 |
| 33 | Tiến độ lớp, mở sớm unit, báo cáo số buổi dạy | FR-CLS-05..07 | P1 | hạng mục 30–32, 34, BQ-12 |
| 34 | Học tuần tự và bài kiểm tra chương, cuối khóa | FR-LMS-04, FR-EXAM-02, 03 | P1 | #11, BQ-07 |
| 35 | Đăng ký có ngày sinh và phụ huynh chấp thuận | FR-AUTH-01 | P1 | BQ-17 |

**Đối chiếu với GitHub Project:** hạng mục 1–29 là issue #14–#42 (số issue = số hạng mục + 13). Hạng mục 30–35 là issue #59–#64 (hạng mục 30 = #59, 31 = #60, 32 = #61, 33 = #62, 34 = #63, 35 = #64). Các số "#" trong cột "Phụ thuộc" ở bảng này là số hạng mục, không phải số issue.

## 3. Cột mốc (theo D-126)

Mục tiêu của chủ dự án (D-126): hoàn thiện toàn bộ web, gồm khóa tự học và khóa có lớp, vào 30/11/2026 để lên staging (chủ dự án cập nhật 23/11; trước đó là khoảng 20/11 đến 19/12). Ngày chỉ là hạn làm xong, ước tính chưa kiểm chứng nguồn lực; thời điểm đưa vào sử dụng do cấp trên quyết định (D-123). Mốc ngày thay các ngày của D-103 và D-123. App mobile (M6) làm sau web, chưa gắn ngày.

| Mốc | Nội dung | Gồm hạng mục | Ngày dự kiến (hạn) | Trạng thái |
|---|---|---|---|---|
| MS | Staging: chuẩn bị server, deploy bản web đầy đủ tính năng lên `main` (chủ dự án đặt, 23/11) | — | 30/11/2026 | Chưa bắt đầu |
| M1 | Nền quản trị: role, sản phẩm, lượt theo khóa, nhân viên | 1, 2, 3, 9 | 30/11/2026 | Đang làm |
| M2 | Nội dung: CMS đủ để Phòng Đào tạo nhập khóa, câu hỏi, đề | 4, 5, 11, 20 | 30/11/2026 | Đang làm |
| M3 | Học viên web: từ đăng ký tới làm bài tập, thời gian, tạm dừng | 6, 7, 8, 35 | 30/11/2026 | Đang làm |
| M4 | IELTS và thi: luyện tập R/L/W, thi khóa, học tuần tự, kiểm tra chương | 12, 13, 14, 34 | 30/11/2026 | Đang làm |
| M5 | Nói, hỗ trợ, mua thêm: chấm nói, ticket, gói lượt, Luyện thêm, phụ đề | 15–19, 21 | 30/11/2026 | Đang làm |
| M6 | App Flutter đủ tính năng học viên (làm sau web, D-123) | 10 + màn học viên | chưa gắn ngày | Đang làm khung |
| M7 | Sẵn sàng ra mắt: dashboard, load test, backup, giám sát | 22, 23 | 10/12/2026 | Chưa bắt đầu |
| M10 | P2 web: IELTS Speaking luyện tập và thi, chatbox Cam + FAQ, trợ lý AI, Reading ngang (chủ dự án đưa vào bản 30/11, cập nhật 23/11) | 24–27 | 30/11/2026 | Chưa bắt đầu |
| M8 | Cổng thanh toán thật, phát âm từng từ | 28, 29 | chưa gắn ngày | Chờ quyết định |
| M9 | Khóa có lớp (LMS): lớp, buổi học, điểm danh, giao bài, báo cáo giảng dạy | 30–33 | 30/11/2026 | Chưa bắt đầu |

Điều kiện: Figma các màn còn thiếu (#58) xong trong tuần đầu; BQ-02, 03, 07, 12, 17, 19 được trả lời sớm; Phòng Đào tạo soạn nội dung sớm theo. Ngày bắt đầu và hạn từng issue nằm ở trường Start date và Target date của GitHub Project (view Roadmap).

Song song suốt từ M1: **Phòng Đào tạo soạn nội dung** (6 khóa, câu hỏi, đề đầu vào, đề thi khóa, bảng quy đổi, Q&A, FAQ). Đây là đường găng: thiếu nội dung thì không ra mắt được dù code xong.

## 4. Bảng theo dõi tiến độ

Trạng thái: `—` không cần · `Chưa` · `Đang làm` · `Xong` · `Chặn`.

| # | Hạng mục | Figma | BE | WEB | MOB | Nội dung | Ghi chú |
|---|---|---|---|---|---|---|---|
| 1 | Phân quyền hybrid + nhật ký | Chưa | Chưa | Chưa | — | — | Hiện có ADMIN/EDITOR cố định |
| 2 | Sản phẩm, giá, thời hạn | Chưa | Đang làm | Chưa | Chưa | Chưa | BE có `products`, thời hạn cố định 6/12 cần đổi sang cấu hình |
| 3 | Lượt AI theo tuần, theo khóa | Chưa | Chưa | Chưa | Chưa | — | BE đang là ví chung, cần sửa |
| 4 | CMS khóa, video, phụ đề | Chưa | Đang làm | Chưa | — | Chưa | BE có cây khóa, thiếu upload + phụ đề |
| 5 | Câu hỏi 39 dạng | Xong | Đang làm | Chưa | Chưa | Chưa | BE có 7 dạng |
| 6 | Thời gian, tạm dừng | Chưa | Chưa | Chưa | Chưa | — | |
| 7 | Q&A + đầu vào + gợi ý | Đang làm | Đang làm | Chưa | Chưa | Chưa | BE có mục tiêu, trình độ tự chọn |
| 8 | Web học viên cơ bản | Đang làm | Xong | Chưa | — | — | BE gần đủ |
| 9 | Công cụ nhân viên | Chưa | Chưa | Chưa | — | — | |
| 10 | Khung app Flutter | — | — | — | Chưa | — | |
| 11 | Đề thi, quy đổi band | Chưa | Chưa | Chưa | — | Chưa | |
| 12 | IELTS R/L luyện tập + Cam | Xong | Chưa | Chưa | Chưa | Chưa | |
| 13 | Bài thi khóa | Xong | Chưa | Chưa | Chưa | Chưa | |
| 14 | IELTS Writing chấm band | Xong | Đang làm | Chưa | Chưa | Chưa | BE có chấm viết theo rubric PPS |
| 15 | Chấm nói | Xong | Chưa | Chưa | Chưa | — | Chặn: Q-16, Q-17 |
| 16 | Phụ đề + popup từ | Xong | Chưa | Chưa | Chưa | Chưa | |
| 17 | Ticket + chat | Chưa | Chưa | Chưa | Chưa | — | |
| 18 | Gói lượt, gia hạn | Chưa | Chưa | Chưa | Chưa | — | Chặn: BQ-02, BQ-03 |
| 19 | Luyện thêm | Xong | Chưa | Chưa | Chưa | Chưa | |
| 20 | Import Excel | — | Chưa | Chưa | — | Chưa | |
| 21 | Streak, XP, thông báo | Chưa | Xong | Chưa | Chưa | — | |
| 22 | Dashboard | Chưa | Đang làm | Chưa | — | — | |
| 23 | Load test, backup, giám sát | — | Chưa | — | — | — | |
| 24 | IELTS Speaking | Xong | Chưa | Chưa | Chưa | Chưa | |
| 25 | Chatbox Cam + FAQ | Chưa | Chưa | Chưa | Chưa | Chưa | |
| 26 | Trợ lý AI | Xong | Chưa | Chưa | Chưa | — | |
| 27 | Reading ngang mobile | Xong | — | Chưa | Chưa | — | |
| 28 | Phát âm từng từ | Chưa | Chưa | Chưa | Chưa | Chưa | Chặn: Q-32..36 |
| 29 | Cổng thanh toán thật | Chưa | Chưa | Chưa | Chưa | — | Chặn: D-18 |

Trạng thái ban đầu do BA ước theo code và Figma ngày 2026-11-13, chưa kiểm chứng bằng chạy thử.

## 5. Công cụ theo dõi trực quan (đề xuất)

| Công cụ | Hợp khi | Ghi chú |
|---|---|---|
| **GitHub Projects** (đề xuất) | Code đã ở GitHub; muốn thẻ việc gắn thẳng với issue, PR, nhánh | Miễn phí; có dạng bảng Kanban, bảng tính, và Roadmap theo ngày; PR merge thì thẻ tự chuyển cột |
| Notion | Muốn Phòng Đào tạo, Kế toán cùng xem và cập nhật mà không cần biết GitHub | Database với view Board / Timeline; không tự nối với PR |
| Linear | Đội dev lớn hơn, cần sprint chặt | Trả phí khi đội lớn |

Gợi ý: dùng **GitHub Projects** cho việc của dev, mỗi hạng mục ở mục 2 là một issue (kèm user story từ [user-stories.md](user-stories.md)), cột trạng thái như mục 4, trường "Ưu tiên" và "Cột mốc". File này giữ làm bản tóm tắt.
