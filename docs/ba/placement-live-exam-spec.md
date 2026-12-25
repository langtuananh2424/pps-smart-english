# Đặc tả: Kiểm tra đầu vào 4 kỹ năng, Viết và Nói thi theo ca (D-262)

Ngày 2026-12-25. Trạng thái: chủ dự án đã duyệt ngày 2026-12-25, cho phép sửa PRD, SRS theo mục 8. Đợt 1 đang làm.
Mã yêu cầu: FR-TEST-01, FR-TEST-02, FR-ADM-06. Lệch PRD/SRS thì PRD/SRS đúng.
Mục 1–11 là bản chủ dự án duyệt, đã sửa phần link phòng thi Nói theo ý chủ dự án cùng ngày (mục 14). Mục 12 trở đi là phần bên kỹ thuật đối chiếu với code trên `develop` và tự quyết.

## 1. Mục đích

Người dùng thật, chưa có tài khoản, làm một đề IELTS trên production và nhận kết quả. Trung tâm có họ tên, số điện thoại và điểm của từng người.

Chủ dự án đã chốt (2026-12-25):

- Khách nhập họ tên và số điện thoại trước khi làm.
- Chỉ có một đề đang mở thì vào thẳng đề đó; từ hai đề trở lên thì người dùng chọn.
- Nghe, Đọc (phần hệ thống tự chấm) thi lúc nào cũng được, xong hiện kết quả ngay.
- Đường vào mặc định chỉ kiểm tra các kỹ năng chấm được ngay. Người dùng ẩn danh phải có link làm bài mới được làm đủ kỹ năng.
- Giáo viên xem được số điện thoại đầy đủ.
- Viết và Nói thi theo ca, giáo viên thật chấm. Đề Nói hiện trong lúc chờ chấm Viết; điểm Viết hiện ngay khi chấm xong; cuối cùng thi Nói online.
- Kết quả được lưu, xem được ở trang quản trị.
- Không gợi ý khóa học, không chuyển khách sang trang đăng ký.

Không làm: đặt lịch lặp lại, gọi video trong hệ thống, OTP, SMS, xuất Excel, Cam chấm Viết hoặc Nói, mobile.

**Hỏng nếu:** khách bị bắt đăng ký mới xem được điểm; bài Viết đã nộp bị mất; khách này xem được bài hoặc số điện thoại của khách khác.

## 2. Phương án

| Phương án | Được, mất |
|---|---|
| **A. Mở rộng lượt kiểm tra đầu vào thành nhiều chặng** (chọn) | Dùng lại lưu nháp, đồng hồ máy chủ, tự nộp, token khách. Phải thêm trạng thái chặng và màn chấm |
| B. Tạo tài khoản tạm và lớp tạm, dùng màn chấm bài giao | Có sẵn màn chấm, nhưng sinh tài khoản rác và kéo theo quyền lớp, khóa, sĩ số |
| C. Ba bài thi rời nhau | Từng phần đơn giản, nhưng phải ghép người và điểm bằng tay |

## 3. Luồng của khách

Hai đường vào:

| | Đường mặc định | Link làm bài |
|---|---|---|
| Ai vào được | Mọi người | Người có link còn hiệu lực |
| Chọn đề | Một đề thì vào thẳng, từ hai đề thì chọn | Đề gắn sẵn trong link, vào thẳng |
| Kỹ năng | Chỉ phần chấm được ngay (Nghe, Đọc, Ngữ pháp) | Đủ kỹ năng của đề |
| Kết quả | Band từng kỹ năng và band chung của các phần đã làm, xong là kết thúc | Như trên, rồi chọn ca, Viết, Nói, band tổng |

Đề có cả Viết, Nói vẫn dùng được ở đường mặc định, hai phần đó bị ẩn. Bài làm ở đường mặc định không nâng lên thành bài đủ kỹ năng; có link thì làm bài mới. Các bước 3–8 dưới đây chỉ dành cho link làm bài.

1. Mở "Kiểm tra đầu vào". Chỉ có một đề đang xuất bản (tính cả hai dạng IELTS và CEFR) thì bỏ qua bước chọn dạng và chọn đề, vào thẳng màn thông tin của đề, không có nút "Quay lại" về bước chọn. Từ hai đề trở lên thì chọn dạng rồi chọn đề như hiện nay. Sau đó nhập họ tên (2–100 ký tự) và số điện thoại Việt Nam. Dưới form ghi mục đích thu thập và link điều khoản. Sai thì báo tại ô.
2. Làm Nghe, Đọc, lúc nào cũng được. Nộp hoặc hết giờ thì hiện số câu đúng và band từng kỹ năng. Đường mặc định hiện thêm band chung và kết thúc ở đây.
3. Màn kết quả hiện mã dự thi (có nút chép, kèm câu nhắc lưu lại để vào thi Viết, Nói) và danh sách ca còn chỗ. Mã hiện lại ở màn chờ ca. Khách chọn một ca. Trước giờ mở ca thì đổi ca được. Chưa có ca thì báo "Chưa có ca thi", mã vẫn dùng được sau này.
4. Đến giờ, khách mở lại trang trên máy cũ, hoặc nhập số điện thoại + mã dự thi trên máy bất kỳ. Trong khung giờ vào thi, nút "Bắt đầu Viết" mở.
5. Làm Viết, đồng hồ riêng, mặc định 60 phút. Lưu nháp liên tục, hết giờ máy chủ tự nộp.
6. Chuyển sang màn chuẩn bị Nói: thấy đề Nói, trạng thái "Giáo viên đang chấm bài Viết". Có điểm thì band và nhận xét tự hiện, không cần tải lại trang.
7. Giáo viên mời thi Nói: có link thì hiện nút "Vào phòng", mở link Google Meet hoặc Zoom ở tab mới; không có link thì hiện "Đến lượt bạn thi Nói. Giáo viên sẽ hướng dẫn vào phòng." Giáo viên chấm luôn mà không mời thì khách chờ như thường.
8. Giáo viên nhập điểm Nói: khách thấy band Nói và band tổng.

Luồng lỗi:

- Link sai, hết hạn, hết lượt hoặc bị thu hồi: báo "Link không còn hiệu lực" kèm nút làm bài ở đường mặc định. Lượt đã bắt đầu thì vẫn làm tiếp được.
- Ca đầy giữa lúc chọn: báo "Ca đã đủ người", chọn ca khác.
- Đến sau khung giờ vào thi: không bắt đầu Viết được, chọn ca khác.
- Sai mã hoặc số điện thoại: một câu báo lỗi chung, không nói sai cái nào.
- Mất mạng: bài lưu trên máy, có mạng thì gửi tiếp.
- Mở trên máy mới bằng mã: máy cũ mất quyền, tránh hai máy ghi đè nhau.
- Vắng Nói: giáo viên bấm "Vắng"; điểm đã có vẫn giữ, không có band tổng; khách chọn được ca khác để thi riêng phần Nói.
- Ca bị hủy: khách được yêu cầu chọn ca khác khi mở lại bài; nhân viên liên hệ qua số điện thoại.

Học viên đã đăng nhập: cùng luồng, họ tên điền sẵn, vẫn nhập số điện thoại; quy tắc số lần làm lại và gợi ý khóa giữ như hiện nay. Khách sau này đăng ký thì bài cũ không tự gắn vào tài khoản.

## 4. Luồng của nhân viên

- **Soạn đề** (quyền `cms.manage`): đề IELTS nhận thêm câu Viết và Nói, có ô thời gian Viết. Phần Nói chỉ là nội dung đề, khách không ghi âm.
- **Link làm bài** (quyền `cms.manage`): chọn đề, số lượt dùng (mặc định 1, tức mỗi người một link; 0 là không giới hạn, để gửi cho nhóm; vẫn theo ngày hết hạn và thu hồi được), ngày hết hạn (mặc định 30 ngày), ghi chú. Chép link, xem đã dùng bao nhiêu lượt và bởi ai, thu hồi. Theo cách làm của link kích hoạt đang có.
- **Ca thi** (quyền `cms.manage`): tạo, sửa, hủy ca gồm ngày, giờ mở, hạn cuối vào thi, số chỗ, link phòng Nói (không bắt buộc; người có `placement.grade` cũng sửa được riêng ô này). Không giảm số chỗ xuống dưới số người đã chọn. Một ca dùng cho mọi đề có Viết, Nói.
- **Chấm đầu vào** (quyền mới `placement.grade`, mặc định Admin và Giáo viên): danh sách theo ca, bài nộp trước đứng trước, tự làm mới. Bấm "Nhận chấm" để giữ bài; Admin gỡ được người đang giữ. Đọc bài viết, nhập band Viết và nhận xét. Nhận lượt Nói, bấm "Mời vào thi" (link tự điền theo ca, sửa hoặc để trống được), nhập band Nói và nhận xét. Khách đã ở sẵn trong phòng thì bỏ qua bước mời.
- Mời hoặc chấm Nói được ngay khi khách đã nộp Viết, không bắt buộc chấm Viết xong trước.
- Sửa điểm sau khi gửi được; ghi nhật ký người sửa, giá trị cũ và mới (FR-ADM-05).
- **Kết quả đầu vào** (quyền `student.view` hoặc `placement.grade`): tìm theo tên, số điện thoại; lọc theo đề, ca, trạng thái. Danh sách che số, trang chi tiết hiện đủ số cho mọi người có quyền xem, kể cả giáo viên. Mã dự thi chỉ Admin và Hỗ trợ thấy, để đọc lại cho khách quên mã. Nhân viên có `cms.manage` gỡ được chỗ của một lượt khỏi ca.

## 5. Quy tắc

- Band Viết, Nói: 0–9, bước 0,5, giáo viên nhập một con số cho cả kỹ năng.
- Band tổng = trung bình các kỹ năng của đề, làm tròn kiểu IELTS như hiện nay; chỉ có khi đủ mọi kỹ năng.
- Máy chủ quyết định lượt có đủ kỹ năng hay không theo link lúc bắt đầu; đường mặc định không bao giờ trả đề Viết, Nói, kể cả khi gọi thẳng API.
- Lượt dùng của link trừ khi bắt đầu làm bài, có khóa dòng để không vượt số lượt. Số lượt 0 thì không chặn, vẫn đếm số người đã dùng.
- Đề Viết chỉ trả về khi khách bắt đầu Viết; đề Nói chỉ trả về sau khi nộp Viết.
- Một lượt giữ một chỗ trong một ca. Chỗ được tính trong giao dịch có khóa dòng ca, không vượt số chỗ khi nhiều người chọn cùng lúc.
- Lượt bỏ dở: xem mục 10. Lượt đã nộp có câu trả lời thì giữ.
- Mỗi lần mở lượt mới là một bản ghi mới, kể cả trùng số điện thoại.
- Số cấu hình được: số chỗ mặc định 10; thời gian Viết 60 phút; bắt đầu bài 100 lượt/giờ mỗi mạng (hiện là 5) và 2000 lượt/giờ toàn hệ thống (hiện là 500); nhập mã sai 10 lần/giờ cho mỗi cặp mạng và số điện thoại (chỉ đếm lần sai); màn chờ tự làm mới 10 giây.

## 6. Dữ liệu và bảo mật

- `placement_links`: mã link ngẫu nhiên, đề, số lượt tối đa, đã dùng, hết hạn, thu hồi, ghi chú, người tạo. `placement_attempts` thêm cột link.
- `placement_sessions`: giờ mở, hạn vào, số chỗ, link phòng Nói (cho phép trống), trạng thái, người tạo.
- `placement_attempts` thêm: họ tên, số điện thoại, mã dự thi (8 ký tự ngẫu nhiên, bỏ ký tự dễ nhầm, duy nhất), ca, giờ bắt đầu, hạn và giờ nộp Viết, nháp và bài Viết, link phòng, trạng thái Nói.
- `placement_manual_grades`: lượt, kỹ năng, người giữ, band, nhận xét, giờ chấm; mỗi lượt và kỹ năng một dòng.
- Migration chỉ thêm cột cho phép trống và bảng mới, chạy được với dữ liệu cũ.
- Khách chỉ đọc, ghi lượt của mình bằng token; nhập đúng số điện thoại + mã thì cấp token mới.
- Bài viết và nhận xét hiển thị dạng chữ thuần. Link phòng chỉ nhận https; máy chủ chỉ trả link cho khách sau khi khách được mời, kể cả link chung của ca.
- Không ghi số điện thoại, mã hay token vào log.

## 7. Thứ tự làm

| Đợt | Nội dung |
|---|---|
| 1 | Form họ tên, số điện thoại; kết quả Nghe, Đọc hiện ngay; màn Kết quả đầu vào. Đưa lên production dùng thật được từ đây với đề chỉ có Nghe, Đọc |
| 2 | Link làm bài, ca thi, mã dự thi, phần Viết, màn chấm |
| 3 | Phần Nói và band tổng 4 kỹ năng |

Test bắt buộc: không có link thì không lấy được đề Viết, Nói; nhiều người tranh lượt cuối của link; khách này không đọc được lượt của khách khác; nhiều người tranh chỗ cuối của ca; nộp Viết đúng lúc máy chủ tự nộp; hai giáo viên cùng nhận một bài; đề Viết, Nói không lộ trước chặng; chạy trọn luồng trên trình duyệt.

## 8. Sửa tài liệu (đã được phép)

- `decisions.md`: thêm D-262, thay phần "khách phải đăng nhập mới xem kết quả", "không có Writing/Speaking" của D-39 và D-90.
- PRD, SRS: sửa FR-TEST-01, FR-TEST-02, FR-ADM-06 và ma trận quyền theo mục 3–5.

## 9. Việc ngoài code trước khi mở

- Pháp chế duyệt câu thông báo thu số điện thoại, thời hạn lưu và trường hợp dưới 18 tuổi. Nội dung điều khoản hiện còn trống.
- Phòng Đào tạo nhập đề và bảng quy đổi band Nghe, Đọc.
- Lần đầu triển khai production: checklist P0 và mã hóa ổ đĩa (NFR-SEC-08).

## 10. Các điểm đã hỏi chủ dự án (2026-12-25)

Đã trả lời:

- Giáo viên xem được số điện thoại đầy đủ. NFR-SEC-08 hiện chỉ nói về email nên cần thêm một câu cho số điện thoại.
- Hạn chế lượt giả bằng link làm bài. Không áp quy tắc mỗi số điện thoại một chỗ.

Theo đề xuất của bên kỹ thuật, chủ dự án duyệt cùng bản thiết kế:

- Lượt không có câu trả lời nào thì xóa sau 3 ngày kèm tên và số điện thoại.
- Học viên đã đăng nhập làm đủ kỹ năng: trong lúc chờ chấm, gợi ý khóa theo Nghe, Đọc, ghi rõ "tạm tính".
- Vắng Nói rồi thi lại: chấp nhận khách đã biết đề, giáo viên tự đổi câu hỏi.

Bên kỹ thuật tự chọn: học viên đã đăng nhập cũng cần link mới làm đủ kỹ năng.

## 11. Lưu ý kỹ thuật từ lượt rà soát (2026-12-25)

- Bộ chấm đang tính câu không tự chấm được là 0 điểm, và xuất bản đề đòi bảng band cho mọi kỹ năng: loại Viết, Nói khỏi cả hai.
- API bắt đầu đang trả mọi câu của đề: máy chủ phải lọc theo chặng.
- Màn kết quả ẩn band kỹ năng khi chưa có band tổng: thêm trạng thái kết quả một phần; khách không thấy khối khóa học.
- Thêm API đọc lượt theo token cho tải lại trang, tự nộp và màn chờ.
- Bỏ tự gắn bài vào tài khoản khi đăng nhập và API claim.
- Máy cũ mất quyền thì dừng gửi nháp và báo "Bài đã mở trên máy khác".
- Đổi ca được trước giờ mở, sau khi lỡ hạn vào hoặc khi ca hủy, miễn chưa bắt đầu Viết. Đang viết mà ca bị hủy thì vẫn làm hết. Thi lại riêng Nói thì bỏ qua chặng Viết.
- Lưu điểm phải khóa dòng và kiểm người đang giữ; Nói có lượt nhận riêng trước khi mời.
- Job tự nộp cần thêm phần Viết, cùng cách khóa dòng và ân hạn 30 giây.
- Khi sửa SRS, thay cả hai câu "Writing/Speaking chấm AI" (FR-TEST-01) và "level tạm tính từ phần đã chấm" (FR-TEST-02).

## 12. Đối chiếu với code và phần bên kỹ thuật tự quyết

| Chỗ trong code | Quyết định |
|---|---|
| `app.placement.preview-ip-limit` = 60 lượt/giờ: một phòng máy chung mạng bị chặn ở bước xem đề, trước cả hạn mức bắt đầu 100 | Nâng mặc định lên 600, vẫn chỉnh được |
| `PlacementTimeoutJob` tự nộp mọi lượt hết giờ, kể cả bài trống, nên `PlacementGuestCleanupJob` (chỉ xóa lượt chưa nộp) gần như không còn gì để xóa | Điều kiện xóa đổi thành "lượt của khách, quá 3 ngày, không có câu trả lời ở cả nháp và bài nộp", dù đã tự nộp. Còn nháp thì không xóa |
| Lượt trống của học viên đã đăng nhập tính vào số lần làm lại | Không xóa, để không trả lại lượt |
| `POST /claim`, `GuestGate`, `requiresLogin` | Bỏ. Cột `claimed_at` giữ lại trong DB (không xóa cột đang có dữ liệu) |
| Khách đã nộp trước bản này, máy còn token | Mở lại trang thì đọc kết quả bằng token |
| Kết quả của khách sau khi nộp | Tải lại trang trong cùng tab vẫn thấy; đóng tab là hết, để người dùng sau trên máy chung không thấy kết quả của người trước. Từ đợt 2, lượt làm bằng link giữ trên máy theo mục 3 bước 4 |
| Bài dở của khách trên máy dùng chung | Còn giờ: chọn "Tiếp tục bài đang làm" hoặc "Làm bài mới". Hết giờ mà mở ở tab khác: về form, không hiện kết quả; trung tâm vẫn xem được. Bài dở của học viên chỉ hiện khi đúng người đó đăng nhập |
| Log của nginx | Không ghi query và Referer, vì ô tìm kiếm của nhân viên có thể chứa số điện thoại |
| Số điện thoại Việt Nam | Số di động: 10 số, đầu 03, 05, 07, 08, 09; nhận `+84`, `84`, dấu cách, dấu chấm, gạch, ngoặc. Lưu dạng `0xxxxxxxxx`. Không nhận số cố định |
| Học viên bắt đầu lại lượt đang dở | Trả lượt cũ, cập nhật họ tên và số điện thoại vừa nhập |
| Quyền `placement.grade` | Tạo ngay ở đợt 1 vì màn Kết quả đầu vào dùng nó. Hỗ trợ, Trợ giảng, Giáo vụ đang có `student.view` nên cũng xem được, kể cả số điện thoại đủ |
| Lượt cũ chưa có tên, số điện thoại | Vẫn hiện trong danh sách, ghi "Chưa có tên" |
| Số điện thoại che trong danh sách | `090***4567`: 3 số đầu, 4 số cuối |

## 13. Đợt 1

**Tác nhân:** khách, học viên; nhân sự có `student.view` hoặc `placement.grade`.

### 13.1. Máy chủ

- Migration `V102`: `placement_attempts` thêm `full_name varchar(100)`, `phone varchar(15)`, cả hai cho phép trống; thêm quyền `placement.grade` cho `ADMIN`, `TEACHER`.
- `POST /api/placement/attempts`: body `{testId, fullName, phone}`. Họ tên bỏ khoảng trắng thừa, 2–100 ký tự (`placement_name_invalid`); số sai thì `placement_phone_invalid`. Lỗi 400 `validation_failed`, nằm ở `details.fullName`, `details.phone`. Lỗi nhập không tính vào hạn mức.
- `POST /api/placement/attempts/{id}/submit`: trả `{submitted, result}` cho cả khách và học viên. Khách luôn nhận `recommendedCourse = null`.
- `GET /api/placement/attempts/{id}` (header `X-Placement-Token` hoặc đăng nhập): trả `{status: "IN_PROGRESS" | "SUBMITTED", remainingSec, result}`; `result` chỉ có khi đã nộp. Quá hạn cộng ân hạn mà job chưa chạy thì nộp luôn theo nháp rồi trả kết quả. Sai token 403, lượt của người khác 404.
- Bỏ `POST /api/placement/attempts/{id}/claim`.
- `GET /api/admin/placement/results?q=&testId=&status=&page=&limit=`: `CursorPage` theo số trang, mới nhất trước, mặc định 20, tối đa 100 dòng. `status` là `IN_PROGRESS` hoặc `SUBMITTED`. `q` khớp họ tên (không phân biệt hoa thường) hoặc số điện thoại sau khi chuẩn hóa. Mỗi dòng: `id, fullName, phoneMasked, testId, testTitle, kind, guest, status, startedAt, submittedAt, overallBand, overallLevel`.
- `GET /api/admin/placement/results/tests`: `[{id, title}]` các đề đã có lượt làm, cho bộ lọc.
- `GET /api/admin/placement/results/{id}`: như trên, `phone` đủ số, thêm `skills`. Không trả token, câu trả lời.
- Hạn mức mặc định: `guest-ip-limit` 100, `guest-global-limit` 2000, `preview-ip-limit` 600.

### 13.2. Web

- Một đề đang mở thì vào thẳng màn thông tin, không có "Quay lại". Từ hai đề thì như cũ.
- Màn thông tin có form Họ và tên, Số điện thoại, câu mục đích thu thập và link `/dieu-khoan`. Học viên được điền sẵn họ tên.
- Cả luồng `/kiem-tra-dau-vao` không hiện nút Đăng ký, Đăng nhập với khách (chủ dự án yêu cầu 2026-12-25); đầu trang chỉ còn logo.
- Nộp xong hiện kết quả ngay cho khách; khách không thấy khối khóa gợi ý, không có nút đăng ký trong thẻ kết quả.
- Màn "Kết quả đầu vào" ở `/quan-tri/dau-vao/ket-qua` và `/quan-tri/dau-vao/ket-qua/:id`, theo kit `components/staff` (D-194).

### 13.3. Xong khi

- Khách làm trọn bài và thấy điểm mà không đăng nhập, ở 1366 px và 390 px (Playwright).
- Khách này dùng token của mình không đọc được lượt của khách khác; học viên không gọi được API quản trị.
- Nhập sai tên, số thì báo tại ô và không tạo lượt.
- Giáo viên xem được danh sách che số và chi tiết đủ số.
- Lượt trống bị xóa sau 3 ngày, lượt có câu trả lời thì còn.

## 14. Đợt 3: link phòng thi Nói (chủ dự án duyệt 2026-12-25)

Câu hỏi của chủ dự án: giáo viên đã có phòng và khách đã vào sẵn thì có cần link không. Chốt:

1. Link phòng đặt sẵn ở ca thi, không bắt buộc, dán một lần dùng chung cho cả ca.
2. Khi mời từng khách, link tự điền theo ca; giáo viên đổi được thành phòng riêng hoặc để trống.
3. Không mời vẫn chấm được: giáo viên nhận lượt Nói rồi nhập điểm. Dùng được cả khi thi Nói trực tiếp tại trung tâm.

Giữ nút "Mời vào thi" để khách chỉ thấy link khi tới lượt. Phòng chung thì người chờ nghe được câu hỏi của người trước: màn chấm nhắc giáo viên bật phòng chờ của Zoom hoặc Meet.

Test thêm: khách chưa được mời không nhận được link của ca; mời với link trống; chấm Nói khi chưa mời.
