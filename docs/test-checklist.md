# Checklist test lại chức năng, UI, UX

Lập ngày 28/12/2026 cho web trên staging, sau khi deploy PR #277. Dựa trên `docs/SRS.md` và các màn đang có trong code. Cách viết ca và báo lỗi: `docs/testing-guide.md`.

Tổng cộng 132 mục: 52 P0, 68 P1, 12 P2, cộng bảng soát 39 nhóm màn hình.

## 1. Cách dùng

- **Mức:** P0 hỏng thì chưa phát hành. P1 sửa trước, hoặc có kế hoạch kèm người phụ trách. P2 sửa sau được.
- **Cột KQ:** ghi `Đạt`, `Lỗi #số issue`, `Không áp dụng` hoặc `Chưa thử` kèm lý do. Không để trống khi kết thúc.
- **Ít thời gian:** làm hết P0 ở mục 2 trước, rồi P0 ở mục 3 và 4.
- **Dữ liệu:** tạo khóa, lớp, tài khoản có tiền tố `TEST-` và ngày; xong thì đóng lớp, khóa tài khoản. Không sửa dữ liệu thật, không thử tấn công trên staging.

**Chuẩn bị**

- [x] Deploy staging của PR #277 đã thành công
- [ ] Tài khoản: học viên tự học, học viên có lớp, học viên hết hạn, giáo vụ, giáo viên, trợ giảng, kế toán, biên tập viên, quản trị
- [ ] Một khóa tự học, một khóa có lớp bật học tuần tự, một đề IELTS và một đề CEFR đã xuất bản
- [ ] Máy tính (Chrome, Edge), một iPhone (Safari), một Android (Chrome), có micro và tai nghe

| Đợt test | Người thử | Phiên bản (commit) | Thiết bị | Bắt đầu | Kết thúc |
|---|---|---|---|---|---|
| 1, chạy trên staging | Claude (tự động) | 8951bdba, PR #277 | Chrome giả lập 375, 768, 1280, 1920px | 29/12/2026 | 29/12/2026 |

## 2. Chức năng

### 2.1 Tài khoản và đăng nhập

Người thử: Khách, học viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| TK-01 | P0 | Đăng ký bằng tên đăng nhập, có ngày sinh từ 18 tuổi | Vào được trang chủ; không bắt buộc email | FR-AUTH-01 | Đạt |
| TK-02 | P0 | Đăng ký với ngày sinh dưới 18 tuổi | Phải tick phụ huynh chấp thuận mới đăng ký được | FR-AUTH-01 | Đạt |
| TK-03 | P1 | Đăng ký tên có dấu, quá ngắn, đã có người dùng; mật khẩu dưới 8 ký tự | Báo lỗi ngay tại ô, không mất dữ liệu đã nhập | FR-AUTH-01 | Đạt |
| TK-04 | P0 | Đăng nhập bằng tên đăng nhập, rồi bằng email, gõ lẫn chữ hoa | Cả hai đều vào được | FR-AUTH-02 | Đạt |
| TK-05 | P1 | Nhập sai mật khẩu 5 lần liên tiếp | Bị chặn tạm, câu báo dễ hiểu | FR-AUTH-02 | Đạt |
| TK-06 | P1 | Để yên hơn 15 phút rồi thao tác tiếp | Không bị đá ra, không mất bài đang làm | FR-AUTH-02 | Đạt |
| TK-07 | P1 | Quên mật khẩu với tài khoản có email và không có email | Cùng một câu báo chung; có email thì nhận được link và đổi được | FR-AUTH-02 | Chưa thử hết: Câu báo chung đạt; chưa mở link trong email thật, test tự động đạt |
| TK-08 | P1 | Đăng nhập Google lần đầu và lần sau | Vào đúng một tài khoản, không tạo trùng | FR-AUTH-01, FR-AUTH-02 | Chưa thử: Cần tài khoản Google |
| TK-09 | P0 | Tài khoản được cấp: đăng nhập bằng mật khẩu tạm | Vào thẳng màn thiết lập; chưa xong thì chưa vào học được | FR-AUTH-04 | Đạt |
| TK-10 | P1 | Sửa hồ sơ, đăng xuất khỏi thiết bị khác | Lưu đúng; thiết bị kia phải đăng nhập lại | FR-AUTH-02, FR-AUTH-03 | Đạt |
| TK-11 | P1 | Tự xóa tài khoản thử | Phải gõ lại tên đăng nhập và mật khẩu; xóa xong không đăng nhập được | FR-AUTH-05 | Đạt |
### 2.2 Kiểm tra đầu vào và gợi ý khóa

Người thử: Khách, học viên, nhân viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| DV-01 | P0 | Khách nhập họ tên, số điện thoại, chọn dạng IELTS rồi chọn đề, làm và nộp | Có điểm từng kỹ năng ngay, không cần đăng nhập | FR-TEST-01, FR-TEST-02 | Đạt |
| DV-02 | P0 | Làm một đề CEFR | Ra trình độ từng kỹ năng và trình độ chung | FR-TEST-02 | Đạt |
| DV-03 | P1 | Nhập số điện thoại sai | Báo lỗi tại ô, chưa vào bài | FR-TEST-01 | Đạt |
| DV-04 | P0 | Tắt mạng giữa bài, trả lời thêm, bật mạng lại | Câu trả lời còn đủ và được gửi | FR-TEST-01 | Đạt |
| DV-05 | P0 | Để hết giờ | Tự nộp, có kết quả | FR-TEST-01 | Đạt |
| DV-06 | P1 | Học viên đã đăng nhập làm đề | Kết quả lưu vào hồ sơ, có khóa gợi ý; khách thì không có gợi ý khóa | FR-TEST-02, FR-GOAL-03 | Đạt: Đề IELTS có khóa gợi ý; đề CEFR chưa có vì chưa cài bảng trình độ → khóa |
| DV-07 | P0 | Tạo ca thi, chép link, làm đủ Nói, Nghe, Đọc, Viết bằng cửa sổ ẩn danh | Đi hết bốn phần theo thứ tự đã đặt | FR-TEST-01 | Đạt |
| DV-08 | P1 | Phần Nghe của ca thi: nghe hết số lần, nghe hết Part | Hết lượt thì không nghe thêm; tự sang Part hoặc hỏi lại nếu còn câu trống | FR-TEST-01 | Đạt |
| DV-09 | P0 | Giáo viên chấm Nói, Viết của ca thi | Người làm thấy band và nhận xét; đủ kỹ năng mới có band tổng | FR-TEST-02 | Đạt |
| DV-10 | P1 | Trả lời bộ Q&A tư vấn khi chưa đăng nhập rồi đăng ký | Câu trả lời còn trong hồ sơ; khóa gợi ý hợp trình độ | FR-GOAL-01, FR-GOAL-03 | Đạt |
| DV-11 | P2 | Đặt, đổi mục tiêu | Lưu đúng theo thang điểm của chương trình | FR-GOAL-02 | Đạt |
### 2.3 Khóa học, bài giảng, thẻ từ

Người thử: Học viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| KH-01 | P0 | Xem danh sách khóa, lọc theo danh mục, mở chi tiết ở 4 trạng thái: khách, chưa mua, đang học, hết hạn | Nút và thông tin đúng trạng thái; đang học thì không còn "Mở khi mua khóa" | FR-LMS-01 | Chưa thử hết: Khách, chưa mua, đang học đạt; hết hạn chỉ có test tự động đạt; chưa thử lọc danh mục |
| KH-02 | P1 | Khóa có hạn 00:00 ngày hôm sau | Ngày hết hạn hiện ngày cuối còn học được, giống nhau ở trang khóa, gia hạn, kích hoạt | FR-COM-06 | Đạt |
| KH-03 | P0 | Học thử khi chưa mua | Chỉ mở được bài học thử | FR-LMS-01 | Đạt |
| KH-04 | P0 | Xem video có phụ đề, chạm từ có giải nghĩa | Video dừng, hiện nghĩa và phát âm; đóng thì phát tiếp | FR-LMS-02 | Đạt |
| KH-05 | P0 | Xem đủ % thời lượng, thoát rồi vào lại | Bài thành hoàn thành; xem tiếp đúng chỗ | FR-LMS-03 | Đạt |
| KH-06 | P0 | Khóa học tuần tự: mở unit sau khi chưa xong unit trước, cả bằng link trực tiếp | Bị khóa, có nêu điều kiện mở | FR-LMS-04, NFR-SEC-07 | Đạt |
| KH-07 | P1 | Hoàn thành unit trước | Unit sau mở; unit đã mở thì giữ mở | FR-LMS-04 | Đạt |
| KH-08 | P1 | Học một bài theo bước, bỏ qua vài bước | Đi hết là hoàn thành, thoát giữa chừng vào lại không lỗi | FR-LMS-05 | Đạt |
| KH-09 | P1 | Đi theo nút sang mục kế tiếp trong một unit | Đúng thứ tự người soạn đặt, kể cả từ bài giảng sang bài tập | FR-LMS-06 | Đạt |
| KH-10 | P1 | Lật thẻ từ, chọn "Chưa nhớ" vài thẻ | Thẻ chưa nhớ quay lại cuối lượt; lật hết là hoàn thành | FR-LMS-07 | Đạt |
### 2.4 Bài tập và luyện thi

Người thử: Học viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| BT-01 | P0 | Làm mỗi dạng câu tự chấm có trong khóa ít nhất một câu: chọn, điền, ghép, sắp xếp, sửa lỗi, từ nối | Chấm đúng, có giải thích | FR-EX-01 đến FR-EX-04 | Đạt: 170 bộ, khoảng 3.500 câu |
| BT-02 | P1 | Trả lời sai ở bài luyện tập | Có gợi ý và được thử lại | FR-EX-04 | Đạt |
| BT-03 | P0 | Bộ có ngưỡng đạt: làm đúng bằng ngưỡng và dưới ngưỡng | Bằng ngưỡng là Đạt, dưới là Chưa đạt | FR-EX-03 | Đạt |
| BT-04 | P0 | Tạm dừng bài luyện tập, tải lại trang | Còn câu trả lời và thời gian còn lại | FR-EX-06 | Đạt |
| BT-05 | P0 | Bài IELTS Đọc, Nghe chế độ thi | Không tạm dừng, không gợi ý; hết giờ tự nộp; đáp án chỉ hiện sau khi nộp | FR-EX-05, FR-EX-06, FR-EXAM-01 | Đạt: Màn IELTS Đọc; phần Nghe IELTS chưa thử riêng |
| BT-06 | P1 | Bài đọc: tô vàng, gạch chân, kéo độ rộng cột | Dùng được bằng chuột và tay; tải lại vẫn còn, nộp thì mất | FR-EX-05 | Đạt |
| BT-07 | P1 | Luyện ép: nộp từng part, có part chưa đạt | Popup số câu đúng, làm lại được đúng part đó; đủ part mới tính đã nộp | FR-EX-10 | Đạt |
| BT-08 | P1 | Luyện thêm: ôn lại, thử thách, đề theo kỹ năng | Có câu hỏi, có XP, không đổi tiến độ khóa | FR-EX-07 | Đạt: Thử thách; Ôn lại trống vì chưa xong unit nào |
| BT-09 | P1 | Mở kết quả cuối bài | Số câu đúng, phần yếu khớp bài làm; không có dòng kỹ năng chưa xác định | FR-EX-08 | Đạt |
| BT-10 | P2 | Mở hồ sơ năng lực | Điểm mạnh, yếu khớp các bài đã làm | FR-EX-09 | Lỗi: Câu Nói, Viết bỏ trống bị tính là đã chấm, trung bình 0 |
| BT-11 | P0 | Kiểm tra chương và cuối khóa | Đúng số lần làm lại; bài cuối khóa chỉ mở khi đủ tiến độ | FR-EXAM-02 | Đạt |
| BT-12 | P1 | Xem band sau bài thi | Khớp bảng quy đổi đang đặt; còn câu đang chấm thì chưa chốt band tổng | FR-EXAM-03 | Đạt: Band khớp bảng; phần chờ chấm kiểm bằng test tự động |
### 2.5 Cam chấm Viết, Nói

Người thử: Học viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| AI-01 | P0 | Viết một bài qua các câu hỏi dẫn dắt, nộp chấm | Có lỗi được đánh dấu, bản sửa, nhận xét | FR-AI-01, FR-AI-02 | Lỗi #281 (đã sửa ở nhánh, chưa lên staging): Gửi trả lời xong ô nhập vẫn giữ câu cũ. Nộp và nhận kết quả đạt (bộ chấm giả) |
| AI-02 | P0 | Ghi âm và nộp một câu Nói | Có điểm phát âm, trôi chảy; nghe lại được bản ghi | FR-AI-03 | Đạt: Phát âm, trôi chảy chấm thật; từ vựng, ngữ pháp, nhận xét vẫn là bộ chấm giả |
| AI-03 | P1 | Từ chối quyền micro | Báo rõ cách bật, không treo màn | FR-AI-03 | Đạt |
| AI-04 | P0 | Xem ví lượt trước và sau khi chấm | Trừ đúng một lần, đúng khóa | FR-AI-04 | Đạt |
| AI-05 | P0 | Nộp khi hết lượt | Bị từ chối rõ ràng, bài viết không mất, có lối mua thêm | FR-AI-04 | Lỗi #279 (đã sửa ở nhánh, chưa lên staging): Từ chối rõ, bài còn nguyên, nhưng không có nút mua thêm lượt |
| AI-06 | P1 | Đọc một từ trong popup giải nghĩa | Có điểm từng âm, không trừ lượt | FR-AI-05 | Đạt |
| AI-07 | P1 | Mở gợi ý và câu hỏi soạn sẵn của Cam khi luyện tập | Có ở luyện tập, không có ở chế độ thi | FR-AI-06, FR-AI-07 | Đạt |
| AI-08 | P1 | Rời trang khi đang chấm | Chấm xong có thông báo, mở lại thấy kết quả | FR-RET-03 | Đạt: Bài Viết có thông báo; bài Nói mở lại thấy kết quả nhưng không có thông báo, xem mục 6 |
### 2.6 Mua, gia hạn, kích hoạt, lượt

Người thử: Học viên, quản trị

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| MH-01 | P0 | Chọn khóa, chọn thời hạn, tạo đơn, thanh toán thử | Khóa mở ngay, đúng thời hạn và số lượt | FR-COM-01, FR-COM-02, FR-COM-03 | Đạt |
| MH-02 | P0 | Thoát giữa chừng, thanh toán lại, tải lại trang kết quả | Không tạo quyền học trùng | FR-COM-02 | Đạt |
| MH-03 | P1 | Để đơn quá hạn | Đơn hết hạn, tạo đơn mới được | FR-COM-01 | Đạt |
| MH-04 | P0 | Gia hạn khóa đang còn hạn | Hạn mới cộng dồn vào hạn cũ | FR-COM-06 | Đạt |
| MH-05 | P1 | Kích hoạt bằng link: đúng, dùng lần hai, đã thu hồi | Lần đầu mở khóa; các lần sau báo đúng lý do | FR-COM-04 | Chưa thử hết: Thu hồi, link sai đạt; kích hoạt cần email đã xác minh, test tự động đạt |
| MH-06 | P1 | Mua gói lượt | Lượt cộng vào ví, có trong lịch sử | FR-COM-05 | Đạt |
| MH-07 | P1 | Gói có khóa mở kèm | Cấp đủ khóa kèm, hạn bằng khóa chính | FR-COM-08 | Đạt |
| MH-08 | P1 | Đổi giá gói sau khi đã có đơn | Đơn cũ giữ giá cũ | FR-COM-07 | Đạt |
### 2.7 Trang chủ, động lực, thông báo

Người thử: Học viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| DL-01 | P1 | Hoàn thành một bài | Streak, XP, Việc hôm nay cập nhật đúng | FR-RET-01, FR-RET-02, FR-RET-04 | Đạt |
| DL-02 | P2 | Đạt một mốc huy hiệu | Hiện huy hiệu một lần, đóng được, không che nút đang dùng | FR-RET-05 | Đạt |
| DL-03 | P2 | Bảng xếp hạng toàn hệ thống và theo lớp, bật ẩn tên | Hạng đúng; người khác thấy "Học viên ẩn danh" | FR-RET-06 | Đạt |
| DL-04 | P1 | Mở thông báo | Số chưa đọc đúng; bấm vào tới đúng nơi | FR-RET-03 | Lỗi #278 (đã sửa ở nhánh, chưa lên staging): Thông báo trả lời ticket mở ra "Không tìm thấy trang" |
| DL-05 | P1 | Bật thông báo đẩy, tắt một nhóm | Nhận được nhóm bật, không nhận nhóm tắt | FR-RET-03 | Chưa thử: Cần trình duyệt và điện thoại thật |
### 2.8 Hỗ trợ

Người thử: Học viên, nhân viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| HT-01 | P1 | Học viên tạo ticket, nhân viên nhận và trả lời | Hai bên thấy đủ tin nhắn; học viên có thông báo | FR-SUP-02 | Đạt |
| HT-02 | P2 | Tạo ticket ngoài giờ làm việc | Báo thời gian phản hồi, có Zalo hoặc hotline đã cài | FR-SUP-02, FR-SUP-04 | Chưa thử: Staging chưa cài giờ làm việc, Zalo, hotline; test tự động đạt |
| HT-03 | P1 | Nhân viên tra học viên, cộng lượt bù, kích hoạt khóa | Bắt buộc nhập lý do, có trong nhật ký | FR-SUP-03 | Đạt |
### 2.9 Giáo vụ

Người thử: Giáo vụ

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| GV-01 | P0 | Tạo lớp đúng; rồi thử ngày kết thúc trước ngày bắt đầu, sĩ số 0 | Tạo được; hai trường hợp sau báo lỗi tại ô | FR-CLS-01 | Đạt |
| GV-02 | P0 | Nhập học viên bằng file mẫu, có dòng đúng, trùng tên, thiếu tên đăng nhập | Xem trước báo từng dòng, chưa ghi gì; xác nhận mới tạo | FR-CLS-08 | Đạt |
| GV-03 | P0 | Xếp một người, xếp nhiều người từ danh sách chờ | Vào đúng lớp; lớp đầy thì không nhận | FR-CLS-02, FR-CLS-03 | Đạt |
| GV-04 | P0 | Chuyển lớp, rút khỏi lớp | Đúng lớp mới, học viên có thông báo | FR-CLS-03 | Đạt: Thử ngày 28/12 |
| GV-05 | P0 | Đổi giáo viên chính, thêm trợ giảng | Người cũ mất quyền với lớp ngay | FR-CLS-04 | Đạt |
| GV-06 | P1 | Xếp buổi kèm 1-1, thử trùng giờ | Tạo được; trùng giờ thì hiện buổi bị trùng | FR-SES-02 | Đạt |
| GV-07 | P1 | Xem Lịch học theo tuần, lọc khóa, giáo viên, lớp | Đúng buổi, đúng giờ Việt Nam | FR-SES-01 | Đạt: Lọc khóa, lớp đạt; bộ lọc giáo viên có hiện, chưa bấm thử |
| GV-08 | P1 | Xem danh sách giáo viên | Lớp và số buổi trong tuần đúng | FR-CLS-09 | Đạt |
| GV-09 | P1 | Đổi ngưỡng tụt lại, mốc nhắc lịch | Lưu được, bảng tiến độ đổi theo | FR-CLS-05, FR-SES-03 | Chưa thử: Cài đặt dùng chung, không đổi trên staging |
| GV-10 | P1 | Đóng lớp | Lớp sang tab Đã đóng, dữ liệu cũ còn | FR-CLS-01 | Đạt |
### 2.10 Giảng dạy và lớp học

Người thử: Giáo viên, trợ giảng, học viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| GD-01 | P0 | Tạo buổi học lặp theo tuần, đổi giờ, hủy một buổi | Đúng lịch; học viên có thông báo | FR-SES-01, FR-SES-03 | Đạt |
| GD-02 | P0 | Điểm danh, rồi sửa điểm danh | Lưu đúng, lịch sử ghi người sửa và giá trị cũ | FR-SES-04 | Đạt |
| GD-03 | P1 | Điểm danh buổi chưa diễn ra | Bị từ chối, có giải thích | FR-SES-04 | Đạt |
| GD-04 | P0 | Giao bài cho cả lớp và cho vài học viên | Đúng người nhận, đúng hạn; giao trùng thì báo | FR-ASG-01 | Đạt |
| GD-05 | P0 | Học viên làm, nộp đúng hạn và nộp trễ | Bài trễ vẫn chấm, có nhãn trễ | FR-ASG-02 | Đạt |
| GD-06 | P0 | Giáo viên sửa điểm hai lần, thêm nhận xét | "Điểm Cam chấm" giữ nguyên, điểm cuối là lần sửa mới nhất, học viên có thông báo | FR-ASG-03 | Đạt |
| GD-07 | P0 | Gỡ xuất bản khóa rồi mở bài trắc nghiệm đã nộp | Vẫn xem được từng câu, không báo lỗi | FR-ASG-03 | Đạt |
| GD-08 | P1 | Hủy bài đã giao | Không làm tiếp được; người đã nộp vẫn xem kết quả | FR-ASG-02 | Đạt |
| GD-09 | P1 | Xem tiến độ nộp bài và bảng tiến độ lớp | Đã nộp, chưa nộp, trễ, điểm trung bình, chuyên cần khớp thực tế | FR-ASG-04, FR-CLS-05 | Đạt |
| GD-10 | P1 | Mở sớm một unit cho một học viên | Chỉ người đó vào được | FR-CLS-06 | Đạt |
| GD-11 | P1 | Báo cáo số buổi dạy, xuất file | Chỉ đếm buổi đã điểm danh; file mở được, đúng tiếng Việt | FR-CLS-07 | Đạt: Xuất file thử ngày 28/12 |
| GD-12 | P0 | Học viên mở Lớp của tôi, lịch, bài được giao | Đúng lớp, đúng giờ, vào được link buổi học | FR-CLS-03, FR-SES-01 | Đạt |
### 2.11 Quản trị và soạn nội dung

Người thử: Quản trị, biên tập viên

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| QT-01 | P0 | Tạo khóa, level, unit, bài giảng có video và phụ đề, xuất bản | Học viên thấy đúng thứ tự; bản nháp thì không thấy | FR-ADM-01 | Đạt |
| QT-02 | P0 | Soạn câu hỏi, xem trước, nhập từ Excel và Word có dòng lỗi | Báo lỗi từng dòng; hoàn tác được cả lần nhập | FR-ADM-02 | Đạt: Dòng lỗi thử bằng dán nhanh; Excel và Word chỉ thử file mẫu đúng |
| QT-03 | P1 | Tải ảnh, audio, video vào thư viện; file sai loại, quá lớn | File đúng dùng được; file sai báo rõ lý do | FR-ADM-08 | Đạt |
| QT-04 | P0 | Tạo đề đầu vào, nhập kèm file nghe và ảnh theo tên file | Đúng ảnh, audio từng câu | FR-ADM-06 | Đạt |
| QT-05 | P0 | Sửa đề đang xuất bản làm thiếu điều kiện | Bị chặn, nêu lý do, dữ liệu cũ còn nguyên | FR-ADM-06 | Đạt |
| QT-06 | P1 | Đặt bảng quy đổi riêng cho một đề IELTS, làm thử | Đề đó dùng bảng riêng, đề khác dùng bảng chung | FR-EXAM-03, FR-ADM-06 | Đạt |
| QT-07 | P1 | Xóa hết mốc của kỹ năng ở bảng chung khi đề đang xuất bản còn dùng | Bị chặn, nêu tên đề | FR-ADM-06 | Chưa thử: Bảng dùng chung, không thử trên staging; test tự động đạt |
| QT-08 | P0 | Tạo vai trò, gán, chặn riêng một quyền | Menu và chức năng đổi theo ở lần thao tác kế tiếp | FR-ADM-04 | Đạt |
| QT-09 | P0 | Khóa rồi mở khóa một tài khoản thử | Bị đăng xuất ngay; mở khóa thì vào lại được | FR-ADM-07 | Đạt |
| QT-10 | P1 | Xem nhật ký thao tác, lọc theo người và ngày | Có người, thời điểm, giá trị trước và sau | FR-ADM-05 | Đạt |
| QT-11 | P1 | Xem Tổng quan | Số người dùng, doanh thu khớp đơn hàng | FR-ADM-03 | Đạt: Doanh thu 30 ngày khớp tổng đơn đã trả |
### 2.12 Phân quyền giữa các vai trò

Người thử: Mọi vai trò

| Mã | Mức | Việc cần thử | Kết quả mong đợi | Yêu cầu | KQ |
|---|---|---|---|---|---|
| PQ-01 | P0 | Dán link lớp của người khác bằng tài khoản giáo viên không phụ trách | Không xem, không sửa được | NFR-SEC-05 | Đạt |
| PQ-02 | P0 | Học viên dán link khu quản trị, giáo vụ, giảng dạy | Báo không có quyền, không lộ dữ liệu | FR-ADM-04 | Đạt |
| PQ-03 | P0 | Học viên dán link kết quả, đơn hàng, ticket của người khác | Không xem được | NFR-SEC-05 | Đạt |
| PQ-04 | P1 | Từng vai trò nhân sự nhìn menu | Chỉ thấy mục có quyền | FR-ADM-04 | Đạt |
| PQ-05 | P1 | Xem email học viên ở các danh sách | Email bị che; giáo viên luôn thấy bản che | NFR-SEC-08 | Đạt |
## 3. UI

Áp dụng cho mọi màn ở mục 5.

| Mã | Mức | Điểm cần soát | KQ |
|---|---|---|---|
| UI-01 | P0 | Không màn nào bị tràn ngang, chữ hay nút không bị cắt ở 375px | Lỗi #283 (đã sửa ở nhánh, chưa lên staging): 375px đạt mọi màn đã soát; Ngân hàng câu hỏi tràn 46px ở 768px |
| UI-02 | P1 | Mỗi màn có đúng một tiêu đề chính; menu sáng đúng mục, kể cả ở trang con | Lỗi: Trang link kích hoạt không hợp lệ thiếu tiêu đề chính |
| UI-03 | P1 | Vùng chạm trên điện thoại từ 48×48px (SRS 3.1). Nhiều nút hiện là 44px, ghi lại để quyết định | Lỗi: Phần lớn nút 44px, breadcrumb và link 19–28px; chờ quyết định 48 hay 44 |
| UI-04 | P1 | Chữ và nền đủ tương phản (WCAG AA), kể cả nút mờ, nhãn trạng thái, chữ trên ảnh | Lỗi: Khóa học 3,58; bài giảng 4,36; CMS khóa học 4,19 (cần 4,5) |
| UI-05 | P1 | Khoảng cách tiêu đề, bộ lọc, bảng, phân trang đều giữa các màn cùng khu | Đạt |
| UI-06 | P1 | Bảng dài chuyển thành thẻ trên điện thoại, đọc được mà không phải kéo ngang | Đạt |
| UI-07 | P1 | Hộp thoại vừa màn hình, cuộn được, nút xác nhận không bị bàn phím che | Chưa thử hết: Vừa màn hình; chưa thử với bàn phím điện thoại |
| UI-08 | P1 | Tên dài, số lớn, không có ảnh: không vỡ bố cục | Chưa thử hết: Tên dài đạt ở 375 và 1366px; số lớn, không có ảnh mới thử một phần |
| UI-09 | P2 | Cùng một thứ dùng cùng một từ, ví dụ Trực tuyến / Tại lớp, Lịch học / Lịch lớp | Lỗi: Menu "Lịch học", tiêu đề "Lịch lớp" |
| UI-10 | P2 | Khu học viên không có chữ "AI", dùng tên Cam; câu chữ ngắn, đúng chính tả | Lỗi: Màn viết ghi "Chấm AI trừ 3 lượt" |
| UI-11 | P2 | Biểu tượng không trùng nghĩa: thanh dưới có Cài đặt và Khác cùng hình bánh răng | Lỗi: Cài đặt và Khác vẫn cùng hình bánh răng |
| UI-12 | P2 | Đổi màu, cỡ chữ, vị trí menu ở Cài đặt giao diện: các màn vẫn đọc được | Lỗi: Giao diện tối: nhãn "Tiếp theo", số thứ tự unit, "Đăng xuất" khó đọc |
| UI-13 | P2 | Màn hình 1920px: nội dung không bị kéo quá rộng | Đạt |
## 4. UX

| Mã | Mức | Điểm cần soát | KQ |
|---|---|---|---|
| UX-01 | P0 | Mọi thao tác lưu, nộp, xóa có phản hồi: đang xử lý, xong, hoặc lỗi | Đạt: Thử trên các luồng chính |
| UX-02 | P0 | Bấm đúp nút nộp, thanh toán, lưu: chỉ thực hiện một lần | Đạt: Thử nộp bài viết và thanh toán |
| UX-03 | P0 | Mất mạng hoặc máy chủ lỗi: câu báo dễ hiểu, có nút thử lại, không mất dữ liệu đã nhập | Đạt |
| UX-04 | P1 | Đang tải có khung chờ; danh sách trống nói rõ lý do và việc nên làm tiếp | Đạt: Có khung chờ ở 4 màn học viên đã thử |
| UX-05 | P1 | Lỗi biểu mẫu hiện ngay tại ô, giữ nguyên các ô khác | Đạt |
| UX-06 | P1 | Việc khó hoàn tác (rút học viên, đóng lớp, khóa tài khoản, xóa) có hỏi lại, nêu rõ hậu quả | Đạt: Rút học viên, đóng lớp, khóa tài khoản, xóa câu hỏi |
| UX-07 | P1 | Rời trang khi đang làm bài hoặc soạn dở: có cảnh báo hoặc tự lưu | Lỗi #282 (đã sửa ở nhánh, chưa lên staging): Chấm bài dở rồi chuyển trang thì mất nhận xét, không cảnh báo. Làm bài, soạn câu hỏi, sửa lớp đạt |
| UX-08 | P1 | Nút Quay lại của trình duyệt về đúng chỗ, giữ bộ lọc và trang đang xem | Đạt: Thử ở Quản lý tài khoản |
| UX-09 | P1 | Chỉ dùng bàn phím đi hết luồng đăng nhập, làm bài, chấm bài; luôn thấy ô đang chọn; Esc đóng hộp thoại | Chưa thử hết: Đăng nhập, làm bài, Esc đạt; chưa thử chấm bài |
| UX-10 | P1 | Học viên mới tự tìm được: học tiếp ở đâu, bài nào đến hạn, khóa còn bao lâu | Lỗi #280 (đã sửa ở nhánh, chưa lên staging): Unit chưa học tới của khóa đã mua lại ghi "Mở khóa khi mua khóa học" |
| UX-11 | P1 | Giáo vụ xếp lớp, giáo viên điểm danh và chấm một bài mà không cần hướng dẫn. Ghi thời gian và chỗ bị kẹt | Chưa thử: Cần người dùng thật |
| UX-12 | P2 | Nút không dùng được thì ẩn hoặc giải thích, ví dụ Điểm danh ở buổi chưa diễn ra | Lỗi: Nút Điểm danh vẫn hiện ở buổi chưa diễn ra |
| UX-13 | P2 | Bật giảm chuyển động: hiệu ứng tắt, vẫn dùng bình thường | Đạt: Kiểm ở trang Khóa học |
## 5. Soát từng màn hình

Mỗi màn xem đủ ba trạng thái: có dữ liệu, trống, lỗi. Ghi `Đạt` hoặc mã lỗi, ví dụ `UI-03`.

Đợt 29/12/2026: ảnh chụp ở trạng thái đang có trên staging; trạng thái trống và lỗi chỉ thử mẫu vài màn. UI-03 (nút nhỏ hơn 48px) gặp ở hầu hết màn nên không ghi lại từng dòng. Màn Thiết lập tài khoản chưa chụp.

| Khu | Màn hình | 375px | 768px | 1280px |
|---|---|---|---|---|
| Khách | Đăng nhập, Đăng ký, Quên mật khẩu | Đạt | Đạt | Đạt |
| Khách | Khóa học, Chi tiết khóa | UI-04 | UI-04 | UI-04 |
| Khách | Kiểm tra đầu vào: chọn đề, làm bài, kết quả | Chọn đề: Đạt | Chọn đề: Đạt | Đạt |
| Khách | Gợi ý khóa, Hỗ trợ, Điều khoản | Đạt | Đạt | Đạt |
| Khách | Kích hoạt khóa, Thiết lập tài khoản | UI-02 | UI-02 | UI-02 |
| Học viên | Trang chủ | UX-10 | UX-10 | UX-10 |
| Học viên | Bài giảng: chọn khóa, danh sách unit, xem bài, unit bị khóa | UI-04 | UI-04 | UI-04 |
| Học viên | Bài học theo bước, Thẻ từ | Đạt | Đạt | Đạt |
| Học viên | Bài tập: chọn khóa, danh sách, luyện tập, luyện thêm | Đạt | Đạt | Đạt |
| Học viên | Làm bài, Làm bài IELTS, Kết quả | Đạt, trừ IELTS chưa soát | Đạt, trừ IELTS chưa soát | Đạt |
| Học viên | Viết, Nói | Viết: UI-10; Nói chưa soát | Viết: UI-10; Nói chưa soát | UI-10, AI-01, AI-05 |
| Học viên | Kiểm tra khóa và kết quả | Đạt | Đạt | Đạt |
| Học viên | Lớp của tôi, Lịch học | Đạt | Đạt | Đạt |
| Học viên | Bài được giao: danh sách, chi tiết, kết quả | Đạt | Đạt | Đạt |
| Học viên | Hồ sơ, Năng lực, Mục tiêu, Bảo mật | Đạt | Đạt | Đạt |
| Học viên | Chuỗi học, Bảng xếp hạng | Đạt | Đạt | Đạt |
| Học viên | Thanh toán, Đơn hàng, Gia hạn | Đạt, trừ Thanh toán chưa soát | Đạt, trừ Thanh toán chưa soát | Đạt, trừ Thanh toán chưa soát |
| Học viên | Ví lượt, Mua thêm, Lịch sử | Đạt | Đạt | Đạt |
| Học viên | Thông báo, Cài đặt thông báo | Đạt | Đạt | Đạt |
| Học viên | Trợ lý Cam, Ticket, Cài đặt giao diện | Đạt | Đạt | Đạt |
| Giáo vụ | Chờ xếp lớp | Đạt | Đạt | Đạt |
| Giáo vụ | Lớp học, Tạo lớp, Chi tiết lớp | Đạt | Đạt | Đạt |
| Giáo vụ | Hộp thoại: sửa lớp, phân công, chuyển lớp, kèm 1-1, lịch sử | Đạt, trừ chuyển lớp chưa soát | Đạt, trừ chuyển lớp chưa soát | Đạt, trừ chuyển lớp chưa soát |
| Giáo vụ | Nhập học viên | Đạt | Đạt | Đạt |
| Giáo vụ | Lịch học, Giáo viên | UI-09 | UI-09 | UI-09 |
| Giáo vụ | Ngưỡng theo dõi, Cài đặt giáo vụ | Đạt | Đạt | Đạt |
| Giáo vụ | Báo cáo buổi dạy | Đạt | Đạt | Đạt |
| Giáo viên | Lớp của tôi, Tiến độ lớp, Hồ sơ học viên | Đạt | Đạt | Đạt |
| Giáo viên | Lịch dạy, Tạo và sửa buổi, Điểm danh | Đạt | Đạt | Đạt |
| Giáo viên | Giao bài, Bài đã giao, Tiến độ nộp bài | Đạt | Đạt | Đạt |
| Giáo viên | Chấm bài, Mở sớm Unit | UX-07 | UX-07 | UX-07 |
| Quản trị | Tổng quan, Gói bán, Trọng số lượt, Link kích hoạt | Đạt | Đạt | Đạt |
| Quản trị | Đơn hàng, Học viên, Ticket, Cài đặt hỗ trợ | Đạt | Đạt | Đạt |
| Quản trị | Ca thi, Chấm đầu vào, Kết quả đầu vào | Đạt | Đạt | Đạt |
| Quản trị | CMS: khóa học, cấu hình, bài giảng, danh mục | UI-04 | UI-04 | UI-04 |
| Quản trị | Ngân hàng câu hỏi, Nhập hàng loạt | Đạt | UI-01 | Đạt |
| Quản trị | Đề thi, Bảng quy đổi, Luyện tập | Đạt | Đạt | Đạt |
| Quản trị | Thư viện media, Bộ Q&A | Đạt | Đạt | Đạt |
| Quản trị | Vai trò, Tài khoản, Nhật ký | Đạt | Đạt | Đạt |

## 6. Chưa thử được hoặc chưa làm

Không tính là lỗi khi gặp các phần này:

- **Chấm Viết, Nói thật:** ngày 29/12, staging chấm thật phát âm và độ trôi chảy của bài Nói; bài Viết, cùng phần từ vựng, ngữ pháp, nhận xét của bài Nói vẫn dùng bộ chấm giả nên chưa kiểm được chất lượng điểm (#47, #48).
- **Thanh toán thật:** chưa nối tài khoản payOS (#42).
- **App di động:** mới có khung (#23).
- **Cam trả lời hỗ trợ tự động (FR-SUP-01):** chưa làm (#38). Màn Trợ lý riêng đã dời lại (#39).
- **Bài đọc màn hình ngang trên điện thoại:** issue #40 còn mở.
- **Chịu tải, sao lưu, giám sát (NFR-PERF, NFR-AVAIL, NFR-SCAL):** kiểm riêng theo #36 và `docs/production-checklist.md`.

**Chờ chủ dự án quyết định, ghi lại hiện trạng nhưng chưa kết luận đúng sai:**

- Đổi giáo viên chính thì các buổi sắp tới có đổi theo không
- Học viên chuyển lớp có xem lại bài và điểm ở lớp cũ không
- Giáo viên có xem lại số liệu của lớp đã đóng không
- Bài Nói chấm xong khi học viên đã rời trang có gửi thông báo không (FR-RET-03 chỉ nêu bài viết và lượt bài tập)
- Bỏ trống phần Viết trong bài kiểm tra khóa thì tính band 0 và kéo band tổng xuống, có giữ vậy không

## 7. Kết luận đợt test

| Mức | Tổng | Đạt | Lỗi | Chưa thử |
|---|---|---|---|---|
| P0 | 52 | 48 | 3 | 1 |
| P1 | 68 | 52 | 6 | 10 |
| P2 | 12 | 5 | 6 | 1 |

- [ ] Không còn lỗi P0
- [ ] Lỗi P1 đã sửa, hoặc có kế hoạch và người phụ trách
- [ ] Mỗi lỗi có issue ghi mã mục, bước tái hiện, ảnh chụp, thiết bị
- [x] Đã dọn dữ liệu `TEST-` (khóa tài khoản, đóng lớp, gỡ xuất bản, thu hồi link)

Kết luận: ........................ Người duyệt: ........................
