# Đặc tả: Kiểm tra đầu vào 4 kỹ năng, Viết và Nói thi theo ca (D-262)

> **Cập nhật 2026-12-26 (D-263):** gộp Link đầu vào và Ca thi, làm một mạch theo thứ tự chỉnh được, không chờ giờ mở ca. Mục 17 là luồng đang dùng cho lượt làm bằng link; mục 3–16 chỉ còn đúng ở chỗ không trái mục 17.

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

## 15. Đợt 2: link làm bài, ca thi, Viết, chấm Viết

Tác nhân: khách hoặc học viên có link; người có `cms.manage` (đề, link, ca); người có `placement.grade` (chấm); người có `student.view` (xem kết quả). Câu Nói trong đề đầu vào để đợt 3.

### 15.1. Phần bên kỹ thuật tự quyết

| Chỗ | Quyết định |
|---|---|
| Số lần làm lại của học viên | Lượt làm bằng link không bị giới hạn và không tính vào số lần làm lại: link đã có số lượt riêng, tính chung thì học viên đã làm đề đó không dùng được link |
| Mã link | Chỉ lưu hash, link hiện một lần lúc tạo, như link kích hoạt. Mã gửi lên API trong body, không nằm trong đường dẫn, để không vào log |
| Học viên vào thi trên máy khác | Đăng nhập, không dùng mã. Nhập đúng số và mã của bài thuộc tài khoản thì báo cần đăng nhập, kèm link đăng nhập (chỗ duy nhất trong luồng có link này) |
| Giờ Viết và việc có phần Viết | Chụp lại lúc bắt đầu lượt; sửa đề sau đó không đổi lượt đang có |
| Chọn ca | Chọn được cả ca đang trong giờ vào thi. Đang trong giờ vào của ca đã chọn thì không đổi ca |
| Nhả bài đang giữ | Người giữ tự nhả; người có `rbac.manage` (Admin) gỡ của người khác |
| Mã dự thi ở trang quản trị | Người có `student.support` (Admin, Hỗ trợ) |
| Trạng thái trong Kết quả đầu vào | Thay hai trạng thái của đợt 1 bằng sáu trạng thái ở 15.4 |

### 15.2. Dữ liệu (`V103`, chỉ thêm)

- `question_banks.writing_time_limit_sec` (trống = mặc định `app.placement.writing-minutes`, 60). Nới `ck_questions_skill` thêm `WRITING`, `SPEAKING`.
- `placement_links`: `token_hash` duy nhất, `bank_id`, `max_uses` (0 = không giới hạn), `used_count`, `expires_at`, `revoked_at`, `note`, `created_by`, thời điểm tạo, sửa.
- `placement_sessions`: `starts_at`, `entry_until`, `capacity`, `status` (`OPEN`, `CANCELLED`), `created_by`, thời điểm tạo, sửa.
- `placement_attempts` thêm: `link_id`, `exam_code varchar(8)` duy nhất, `session_id`, `writing_time_limit_sec`, `writing_started_at`, `writing_deadline_at`, `writing_submitted_at`, `writing_draft jsonb`, `writing_answers jsonb`.
- `placement_manual_grades`: `attempt_id` (xóa theo lượt), `skill`, `grader_id`, `claimed_at`, `band`, `comment`, `graded_by`, `graded_at`; duy nhất theo (`attempt_id`, `skill`). Tạo dòng khi nộp Viết.
- Index cho: hạn Viết chưa nộp, `session_id`, `link_id`, hàng chờ chấm.

### 15.3. Chặng của lượt làm bằng link

Lượt có `link_id` và đề có câu Viết đi qua các chặng, máy chủ tính, không lưu:

| `stage` | Khi nào | Làm được gì |
|---|---|---|
| `AUTO` | Chưa nộp phần tự chấm | Như đợt 1 |
| `CHOOSE_SESSION` | Đã nộp; chưa có ca, hoặc ca bị hủy (`sessionIssue=CANCELLED`), hoặc lỡ hạn vào (`MISSED`) | Chọn ca |
| `WAITING` | Có ca, chưa tới giờ mở | Đổi ca |
| `READY` | Trong khung giờ vào, chưa bắt đầu Viết | Bắt đầu Viết |
| `WRITING` | Đang viết | Lưu nháp, nộp; ca bị hủy vẫn làm hết |
| `GRADING` | Đã nộp Viết, chưa có band | Chờ |
| `DONE` | Đủ band mọi kỹ năng | Xem kết quả |

Lượt không có link, hoặc đề không có câu Viết: nộp xong là `DONE`.

Quy tắc:

- Câu Viết và **nhóm câu của phần Viết** không bao giờ có trong phản hồi của đường mặc định, của chặng `AUTO`, của danh sách đề hay của API xem link; chỉ API bắt đầu Viết trả về. Đường mặc định cũng không nhận câu trả lời cho câu Viết. Danh sách đề ở đường mặc định không đếm câu Viết.
- Xuất bản đề phải có ít nhất một câu tự chấm. Viết không cần bảng band. Đề CEFR cũng nhận câu Viết, Nói, chấm theo % (D-268, thay quy định cũ); câu Viết trong đề đầu vào luôn có `skill = WRITING`.
- `overall_band` của lượt có phần Viết để trống tới khi đủ band; tính lại mỗi lần sửa điểm. Trong lúc chờ: `pendingSkills` liệt kê kỹ năng chưa có band, khóa gợi ý của học viên tính theo band tạm.
- Thứ tự khóa dòng: lượt, rồi ca, rồi link hoặc điểm.
- Lượt đã chọn ca hoặc đã viết thì không bị dọn dù phần tự chấm trống.

### 15.4. API

**Người làm bài** (token hoặc đăng nhập, trừ hai API đầu):

- `POST /api/placement/links/resolve` `{token}` → `{testId, title, kind, questionCount, timeLimitSec, questionsBySkill, writingTimeLimitSec}`. `questionsBySkill` có cả `WRITING`; `questionCount` chỉ đếm câu tự chấm. Tính vào hạn mức xem trước. Mọi trường hợp không dùng được: 404 `placement_link_invalid`.
- `POST /api/placement/resume` `{phone, code}` → `{attemptId, guestToken}`; cấp token mới, token cũ hết hiệu lực. Mã không phân biệt hoa thường, bỏ dấu cách và gạch. Sai: 404 `placement_code_invalid` (một câu chung). Quá 10 lần sai/giờ cho cặp mạng và số: 429; đúng thì xóa bộ đếm; khóa bộ đếm không chứa số thô. Bài của học viên: 409 `placement_login_required`.
- `POST /api/placement/attempts` nhận thêm `linkToken`. Kiểm: thông tin liên hệ, link hợp lệ và đúng `testId`, hạn mức, rồi mới trừ lượt link bằng một `UPDATE` có điều kiện trong cùng giao dịch. Học viên đang có lượt dở của chính link đó thì nhận lại, không trừ thêm. `Started` thêm `live: boolean`.
- `GET /api/placement/attempts/{id}` thêm `live` (vắng với lượt không có phần Viết): `{stage, code, session: {id, startsAt, entryUntil}|null, sessionIssue: null|"MISSED"|"CANCELLED", writingRemainingSec, writingTimeLimitSec, serverNow, refreshSec}`. Quá hạn Viết cộng ân hạn thì nộp theo nháp ngay tại đây. `refreshSec` mặc định 10, chỉnh được.
- `Result` thêm `pendingSkills: string[]` và `manualSkills: {WRITING: {band, comment}}`; hai trường rỗng với lượt thường.
- `GET /api/placement/my-live` (đăng nhập) → `{attemptId}` của lượt làm bằng link mới nhất chưa `DONE`, hoặc `{attemptId: null}`.
- `GET /api/placement/attempts/{id}/sessions` → ca còn chọn được, sớm trước, tối đa 50: `[{id, startsAt, entryUntil, seatsLeft}]`.
- `PUT /api/placement/attempts/{id}/session` `{sessionId}` → trạng thái lượt. Lỗi 409: `placement_session_full`, `placement_session_unavailable`, `placement_session_locked` (không còn được đổi).
- `POST /api/placement/attempts/{id}/writing/start` → `{deadlineAt, remainingSec, timeLimitSec, questions, groups, draft: [{questionId, text}]}`. Gọi lại khi đang viết trả đúng như vậy, không đổi giờ. Ngoài khung giờ: 409 `placement_writing_closed`.
- `PUT .../writing/draft` `{answers: [{questionId, text}]}` → `{remainingSec}`; `POST .../writing/submit` (body như trên, có thể vắng) → trạng thái lượt. Mỗi bài tối đa 20.000 ký tự. Hết giờ, ân hạn 30 giây, đã nộp: như phần tự chấm.

**Nhân viên:**

- `/api/admin/placement/links` (`cms.manage`): `POST {testId, maxUses, expiresAt, note}` → `{id, url}` (`url` = `<app.base-url>/kiem-tra-dau-vao?link=<mã>`); mặc định 1 lượt, 30 ngày; `maxUses` 0–1000; đề phải đang xuất bản. `GET ?q=&page=` ; `GET /{id}`; `GET /{id}/attempts?page=` (`id, fullName, phoneMasked, startedAt, status`); `POST /{id}/revoke`. Dòng link: `{id, testId, testTitle, maxUses, usedCount, expiresAt, revokedAt, note, createdAt}`.
- `/api/admin/placement/sessions`: `GET ?scope=UPCOMING|PAST&page=` cho `cms.manage`, `placement.grade`, `student.view`; `POST`, `PUT /{id}` `{startsAt, entryUntil, capacity}`, `POST /{id}/cancel`, `DELETE /{id}/attempts/{attemptId}` (gỡ chỗ, chỉ khi chưa bắt đầu Viết) cho `cms.manage`. Dòng ca: `{id, startsAt, entryUntil, capacity, booked, status}`. Lỗi: hạn vào phải sau giờ mở và ở tương lai; số chỗ 1–500 và không dưới số đã chọn (`placement_session_capacity`); ca đã hủy không sửa.
- `/api/admin/placement/grading` (`placement.grade`): `GET ?sessionId=&status=WAITING|CLAIMED|GRADED&page=` bài nộp trước đứng trước: `{attemptId, fullName, phoneMasked, testTitle, sessionId, sessionStartsAt, submittedAt, holder: {id, name}|null, mine, band, gradedAt}`. `GET /{attemptId}` thêm `phone`, `skills`, `writing: {questions: [{id, prompt, promptHtml, payload, media, text, wordCount}]}`, `comment`, `canGrade`, `canRelease`. `POST /{attemptId}/claim`: người khác đang giữ thì 409 `placement_grade_claimed`. `POST /{attemptId}/release`. `PUT /{attemptId}/writing` `{band, comment}`: phải đang giữ (`placement_grade_not_holder`); band 0–9 bước 0,5; nhận xét tối đa 5.000 ký tự, không bắt buộc.
- `/api/admin/placement/results`: thêm lọc `sessionId`; `status` là `IN_PROGRESS`, `NEED_SESSION`, `BOOKED`, `WRITING`, `GRADING`, `DONE`; chi tiết thêm `session`, `manualSkills`, `pendingSkills`, `examCode` (vắng nếu không có `student.support`).
- Kết quả đầu vào theo link (chủ dự án yêu cầu 2026-12-25): dòng và chi tiết thêm `link: {id, note}|null`; lọc thêm `linkId`; `GET /api/admin/placement/results/links` → `[{id, note, testTitle}]` các link đã có lượt làm, mới nhất trước, tối đa 200, quyền như màn kết quả. Link không có ghi chú hiện "Link #id".
- CMS: `PATCH /banks/{id}` và `BankView` thêm `writingTimeLimitSec` (chỉ đề đầu vào IELTS).
- Mọi thao tác ghi của nhân viên ghi nhật ký; nhật ký không chứa mã link, mã dự thi, số điện thoại. Sửa điểm ghi band và nhận xét cũ, mới.

### 15.5. Web, phía người làm

- `/kiem-tra-dau-vao?link=…`: vào thẳng form của đề trong link, ghi thêm phần Viết thi theo ca. Link hỏng: "Link không còn hiệu lực" và nút "Làm bài không cần link".
- Mọi màn đầu của đường mặc định (chọn dạng, chọn đề, form, chưa có đề) có dòng "Đã có mã dự thi?" dẫn tới màn nhập số điện thoại và mã (`?vao-thi=1`).
- Nộp phần tự chấm xong: band từng kỹ năng (chưa có band tổng), mã dự thi có nút chép, câu nhắc lưu mã, danh sách ca.
- Lượt làm bằng link giữ trên máy qua nhiều lần mở trang. Màn chờ có nút "Không phải bài của tôi" để xóa khỏi máy. Đang viết mà mở lại ở tab khác thì hỏi "Viết tiếp" trước, chưa hiện bài; bắt đầu lượt mới thì dọn bài Viết cũ trên máy.
- Màn Viết: đề và ô viết (máy tính hai cột, điện thoại chồng), đếm từ, đồng hồ, chuyển giữa các bài, lưu máy và đồng bộ như phần tự chấm, hỏi lại trước khi nộp.
- Màn chờ tự làm mới theo `refreshSec`, ngừng khi tab ẩn; có điểm thì band và nhận xét tự hiện.
- Token hết hiệu lực giữa chừng: dừng gửi nháp, báo "Bài đã mở trên máy khác", có lối nhập lại mã.

### 15.6. Web, phía nhân viên

Trong nhóm Vận hành: "Link đầu vào", "Ca thi" (`cms.manage`), "Chấm đầu vào" (`placement.grade`), cùng "Kết quả đầu vào". Màn chấm tự làm mới 10 giây. CMS đề đầu vào IELTS: thêm dạng Viết tự luận và ô "Thời gian Viết".

### Triển khai và quay lui đợt 2

Bản đợt 1 chạy được với DB đã có `V103`, nhưng không biết ẩn câu Viết. Quay lui về bản đợt 1 thì phải **ngừng xuất bản mọi đề đầu vào có câu Viết trước**, nếu không đề Viết lộ ở đường mặc định.

### 15.7. Test bắt buộc

Đường mặc định không trả và không nhận câu Viết, kể cả nhóm câu, kể cả khi gửi link sai; nhiều người tranh lượt cuối của link; nhiều người tranh chỗ cuối của ca; giảm số chỗ cùng lúc có người chọn; nộp Viết đúng lúc máy chủ tự nộp; hai giáo viên cùng nhận một bài; người không giữ bài không lưu được điểm; đề Viết không lộ trước giờ; mã cũ hết hiệu lực sau khi vào bằng máy mới; dò mã bị chặn; band tổng chỉ có khi đủ; trọn luồng link → tự chấm → chọn ca → Viết → chấm → thấy điểm trên trình duyệt.

## 16. Đợt 3: thi Nói và band tổng 4 kỹ năng

Nền: mục 3 bước 6–8, mục 4, 5, 14 (link phòng không bắt buộc) và các quy tắc của mục 15.

### 16.1. Phần bên kỹ thuật tự quyết

| Chỗ | Quyết định |
|---|---|
| Đề có Nói mà không có Viết | Không xuất bản được: luồng cho xem đề Nói sau khi nộp Viết |
| Dạng câu | Chỉ `SPEAKING` không biến thể (Part 1–3, thẻ gợi ý); không nhận dạng có video, audio, phản xạ. Khách không ghi âm |
| Hàng chờ chấm | Mỗi dòng là một kỹ năng của một lượt; Viết và Nói có người giữ riêng |
| Vắng | Chỉ người đang giữ lượt Nói bấm được, khi chưa có band; bấm xong thì tự nhả. Bấm nhầm hoặc khách tới muộn: giáo viên "Nhận chấm" lại là gỡ dấu vắng, miễn khách chưa chọn ca mới. Không chọn lại đúng ca vừa vắng |
| Thi lại riêng Nói | Chọn ca như bình thường. Trước giờ mở thì đổi ca được; từ giờ mở thì vào hàng chờ của giáo viên. Không có nút "bắt đầu", nên không có "lỡ giờ": khách không vào thì giáo viên bấm Vắng |
| Ca bị hủy sau khi khách đã nộp Viết | Lần thi đầu: không ảnh hưởng, giáo viên vẫn mời và chấm được. Thi lại: khách chọn ca khác |

### 16.2. Dữ liệu (`V104`, chỉ thêm)

- `placement_sessions.room_url varchar(500)`.
- `placement_attempts`: `has_speaking boolean NOT NULL DEFAULT false` (chụp lúc bắt đầu lượt bằng link), `speaking_invited_at`, `speaking_room_url varchar(500)`, `speaking_absent_at`, `speaking_retake boolean NOT NULL DEFAULT false`.
- `placement_manual_grades`: dòng `SPEAKING` tạo cùng lúc với dòng `WRITING` khi nộp Viết, nếu lượt có Nói.

### 16.3. Chặng sau khi nộp Viết

Tính theo thứ tự, lấy dòng đầu tiên khớp:

| Điều kiện | `stage` | `sessionIssue` |
|---|---|---|
| Lượt có Nói, chưa có band Nói, đã bị đánh vắng và chưa chọn ca mới | `CHOOSE_SESSION` | `ABSENT` |
| Thi lại, chưa có ca hoặc ca bị hủy trước khi được mời | `CHOOSE_SESSION` | trống hoặc `CANCELLED` |
| Thi lại, chưa tới giờ mở ca | `WAITING` | |
| Lượt có Nói, chưa có band Nói | `SPEAKING` | |
| Còn thiếu band Viết | `GRADING` | |
| Đủ band | `DONE` | |

- Chọn ca khi thi lại: đặt `speaking_retake`, xóa dấu vắng, lời mời và link cũ. Đã được mời thì không đổi ca.
- Band tổng chỉ có khi đủ band tự chấm, Viết và Nói; tính lại mỗi lần sửa điểm. `pendingSkills` gồm `WRITING`, `SPEAKING` còn thiếu.
- Câu Nói và nhóm của phần Nói không có trong phản hồi nào cho người làm trước khi nộp Viết. Đường mặc định không đổi.

### 16.4. API

**Người làm bài**

- `live` thêm: `speaking: {invited, roomUrl}|null` (vắng khi lượt không có Nói hoặc chưa nộp Viết). `roomUrl` chỉ có khi đã được mời và lời mời có link; không bao giờ trả link của ca khi chưa mời. `retake: boolean`.
- `GET /api/placement/attempts/{id}/speaking` → `{questions, groups}`; chưa nộp Viết: 409 `placement_speaking_closed`.
- `questionsBySkill` của `links/resolve` có `SPEAKING`. `manualSkills` có `SPEAKING`.
- Chọn ca, danh sách ca: như 15.4, dùng được ở `CHOOSE_SESSION` và `WAITING` khi thi lại.

**Nhân viên**

- `sessions`: dòng ca và body tạo, sửa thêm `roomUrl` (trống được). `PATCH /api/admin/placement/sessions/{id}/room` `{roomUrl}` cho `cms.manage` hoặc `placement.grade`.
- Link phòng: `https`, có tên miền, tối đa 500 ký tự, không có thông tin đăng nhập trong URL; sai: `placement_room_url_invalid` tại ô.
- `grading`: dòng thêm `skill`; lọc thêm `skill=WRITING|SPEAKING`, `status` thêm `ABSENT`. Dòng Nói có trong danh sách từ khi nộp Viết, hoặc từ giờ mở ca khi thi lại; dòng đã vắng chỉ hiện khi lọc `ABSENT`. Thứ tự: chưa chấm trước, rồi theo giờ nộp Viết (thi lại: giờ mở ca).
- `GET /grading/{attemptId}` thêm `speaking: {questions, groups, holder, mine, canGrade, canRelease, band, comment, gradedAt, invitedAt, roomUrl, sessionRoomUrl, absentAt, retake, available}`; vắng khi lượt không có Nói. Phần Viết giữ nguyên trường cũ.
- `POST /grading/{attemptId}/speaking/claim`, `/release`, `/invite` `{roomUrl}`, `/absent`; `PUT /grading/{attemptId}/speaking` `{band, comment}`. Mời, vắng, lưu điểm: phải đang giữ. `invite` gọi lại để đổi link; `roomUrl` trống là mời không link. Lưu điểm không cần đã mời, không cần đã chấm Viết. Đã có band thì không mời, không đánh vắng (409 `placement_speaking_closed`).
- `results`: `status` thêm `SPEAKING` (Chờ thi Nói), `ABSENT` (Vắng Nói); thi lại đã chọn ca là `BOOKED`, ca bị hủy là `NEED_SESSION`. Gỡ chỗ dùng được cho lượt thi lại chưa được mời.
- Mời, vắng, sửa điểm, đổi link phòng của ca: ghi nhật ký; nhật ký không chứa link phòng.
- CMS: đề đầu vào IELTS nhận câu Nói, `skill = SPEAKING`. Xuất bản đề có Nói mà không có Viết: `placement_speaking_needs_writing`.

### 16.5. Web, phía người làm

- Form khi vào bằng link: "Phần Viết, Nói thi theo ca".
- Nộp Viết xong: màn chuẩn bị Nói gồm trạng thái lời mời, đề Nói chia theo Part (thẻ gợi ý rõ ràng), band và nhận xét Viết tự hiện khi có. Mời có link: nút "Vào phòng" mở tab mới (`noopener noreferrer`); mời không link: "Đến lượt bạn thi Nói. Giáo viên sẽ hướng dẫn vào phòng."; chưa mời: "Chờ giáo viên mời thi Nói".
- Được mời thì tiêu đề tab đổi để khách nhận ra khi đang ở tab khác. Màn chờ Nói tự làm mới **cả khi tab ẩn**, vì khách có thể đang chờ ở tab phòng họp.
- Vắng: "Bạn đã vắng phần Nói. Hãy chọn ca khác." kèm danh sách ca; không phải làm lại Viết.
- Có band Nói: hiện band và nhận xét; đủ mọi band thì hiện band tổng.

### 16.6. Web, phía nhân viên

- Chấm đầu vào: cột và bộ lọc Kỹ năng. Trang chấm có khối Nói: đề theo Part, Nhận chấm, ô link phòng (điền sẵn theo ca, sửa hoặc xóa được), "Mời vào thi" / "Mời lại", "Vắng" (hỏi lại), band và nhận xét. Điểm Viết, Nói lưu riêng, không làm mất chữ của nhau. Dòng nhắc: "Phòng chung thì bật phòng chờ để người sau không nghe được đề."
- Ca thi: ô "Link phòng Nói" khi tạo, sửa; giáo viên sửa được ở trang chấm (nút "Dùng cho cả ca").
- Kết quả đầu vào: hai trạng thái mới, band và nhận xét Nói. CMS: soạn câu Nói trong đề IELTS, báo thiếu Viết khi xuất bản.

### Bổ sung sau kiểm thử đợt 3

- `V105` thêm `placement_attempts.writing_session_id`: bài Viết ở lại ca đã thi khi khách chọn ca khác để thi lại Nói. Màn chấm lọc và hiện ca theo từng kỹ năng; `speaking` thêm `sessionId`.
- Đã được mời thi Nói thì sửa giờ hay hủy ca không làm gián đoạn.
- Đánh vắng thì bỏ lời mời và link cũ; gỡ vắng xong giáo viên mời lại.

### Triển khai đợt 3

Thay hẳn bản cũ rồi mới xuất bản đề có câu Nói: bản đợt 2 chạy song song không tạo dòng điểm Nói khi khách nộp Viết. Quay lui về đợt 2 thì ngừng xuất bản đề có Nói; quay lui về đợt 1 xem mục 15.

### 16.7. Test bắt buộc

Đề Nói và nhóm của nó không lộ trước khi nộp Viết và ở đường mặc định; chưa mời không có link phòng, kể cả link của ca; mời link trống; chấm khi chưa mời; hai giáo viên cùng nhận lượt Nói; mời, vắng, lưu điểm cùng lúc; vắng rồi chọn ca mới, giữ điểm Viết; hủy ca của lượt thi lại; band tổng chỉ có khi đủ, chấm Nói trước hoặc sau Viết; link phòng `http:`, `javascript:` bị chặn; trọn luồng 4 kỹ năng trên trình duyệt.

## 17. Ca thi gộp link, làm một mạch theo thứ tự chỉnh được (D-263, chủ dự án duyệt 2026-12-26)

**Vì sao:** chủ dự án thử trên staging, thấy khách phải chờ giờ mở ca mới được làm tiếp, và nhân viên phải tạo link với ca ở hai nơi.

**Đã cân nhắc:** (a) chỉ bỏ ca cho phần Viết, phần Nói xin thi ngay hoặc chọn ca: đã làm thử trên nhánh, chủ dự án đổi trước khi lên staging; (b) bắt buộc thi Nói đúng thứ tự: khách kẹt khi giáo viên chưa có mặt; (c) **làm một mạch, hoãn Nói được**: được chọn.

### 17.1. Ca thi

Một ca = một link làm bài + một link phòng họp. Trường: tên ca (bắt buộc, tối đa 200 ký tự), đề IELTS đang xuất bản (không đổi sau khi tạo), link phòng (`https`, trống được), số người (mặc định 10, `app.placement.session-capacity`; 0 = không giới hạn; tối đa 1000; không dưới số đã dùng), hạn dùng link (mặc định 30 ngày), thứ tự kỹ năng (mặc định Nói → Nghe → Đọc → Viết). Không có giờ mở. Link làm bài xem và chép lại được bất cứ lúc nào (người có `cms.manage`). "Đóng ca" thì link không nhận người mới; ai đã bắt đầu vẫn làm hết.

### 17.2. Luồng của khách

1. Mở link, nhập họ tên, số điện thoại, bắt đầu: nhận mã dự thi, vào phần đầu tiên.
2. **Phần Nói:** thấy đề và nút "Vào phòng" ngay (ca không có link: "Giáo viên sẽ hướng dẫn vào phòng."). Thi xong bấm "Đã thi xong, làm tiếp". Giáo viên chưa có mặt thì bấm "Làm phần khác trước": Nói chuyển xuống cuối. Giáo viên lưu band Nói thì phần này tự xong, màn tự sang phần sau.
3. **Phần Nghe, Đọc, Ngữ pháp, Viết:** màn giới thiệu ghi tên phần, số phút, "Đồng hồ chạy khi bạn bấm bắt đầu."; mỗi phần có đồng hồ riêng, lưu nháp, hết giờ tự nộp. Nộp rồi không quay lại.
4. Nộp phần tự chấm thì thấy ngay band của phần đó. Xong mọi phần: màn kết quả, chờ band Viết, Nói; đủ thì có band tổng.
5. Vào lại bằng số điện thoại và mã trên máy khác, làm tiếp đúng phần đang dở.

Chưa có band Nói thì vẫn mở lại được đề Nói và link phòng ở màn cuối, để bấm nhầm "Đã thi xong" không mất lượt thi.

### 17.3. Quy tắc

- Thứ tự và thời gian từng phần chụp lại lúc bắt đầu lượt; sửa ca hay đề sau đó không đổi lượt đang làm. Link phòng luôn lấy giá trị hiện tại của ca.
- Lượt chỉ có những phần mà đề có câu. Kỹ năng không nằm trong thứ tự của ca thì xếp sau cùng.
- Chỉ phần đang tới lượt mới trả đề: gọi phần khác bị từ chối. Đề Nói trả khi phần Nói đang tới lượt hoặc đã xong. Đường mặc định (không link) giữ nguyên, một đồng hồ chung, không bao giờ trả câu Viết, Nói.
- Link phòng chỉ trả cho lượt của ca đó, khi phần Nói đang tới lượt hoặc đã xong mà chưa có band. Không ghi link phòng, mã link, mã dự thi, số điện thoại vào nhật ký, log.
- Hoãn Nói được khi còn phần khác chưa làm. Giáo viên đang giữ bài vẫn lưu được band; khách tới lượt Nói lại mà chưa có band thì bài được nhả cho người đang trực.
- Thời gian mỗi phần đặt ở đề; để trống thì theo cấu hình `app.placement.skill-minutes.*`: Nghe 30, Đọc 60, Ngữ pháp 30, Viết 60. Đường mặc định vẫn dùng thời gian chung của đề.
- Dọn lượt trống của khách như D-262: sau 3 ngày, không có câu trả lời ở phần nào, chưa xong phần Nói, chưa có band chấm tay.
- Đề có Nói không còn bắt buộc phải có Viết.
- Bỏ: chọn ca, giờ mở, hạn vào, xin thi ngay, mời, đánh vắng, thi lại.

### 17.4. Dữ liệu (`V106`, chỉ thêm)

- `placement_links` là ca thi: `note` dùng làm tên ca; thêm `token varchar(64)` (mã đọc lại được; trống với link cũ), `room_url varchar(500)`, `skill_order varchar(100)` (trống = mặc định).
- `question_banks.skill_time_limits jsonb`: số giây theo kỹ năng tự chấm, trống được. Viết vẫn ở `writing_time_limit_sec`.
- `placement_attempts.stepped boolean NOT NULL DEFAULT false`: lượt làm theo từng phần.
- `placement_steps`: `attempt_id` (xóa theo lượt), `skill`, `position`, `time_limit_sec` (trống với Nói), `started_at`, `deadline_at`, `draft jsonb`, `answers jsonb`, `finished_at`; duy nhất (`attempt_id`, `skill`); index hạn chưa xong.
- Lượt bằng link đã nộp phần tự chấm từ trước: chuyển thành `stepped`, thêm dòng Viết (và Nói) từ các cột cũ. Lượt bằng link còn dở phần tự chấm: giữ kiểu cũ, nộp xong là kết thúc. Bảng `placement_sessions` và các cột cũ giữ lại, không dùng nữa.
- `submitted_at` của lượt `stepped` là lúc xong mọi phần. Dòng điểm `SPEAKING` tạo khi phần Nói tới lượt lần đầu hoặc khi bắt đầu lượt; dòng `WRITING` tạo khi nộp Viết.

### 17.5. API

**Người làm bài** (token hoặc đăng nhập)

- `POST links/resolve` → `{testId, title, kind, sessionName, steps: [{skill, questionCount, timeLimitSec|null}]}` theo thứ tự của ca.
- `POST attempts` với `linkToken` → `{attemptId, guestToken, live: true}`, không kèm đề.
- `GET attempts/{id}` → `{status, remainingSec, result, live}`. `live` (chỉ lượt `stepped`): `{stage, code, steps: [{skill, status: DONE|CURRENT|TODO, timeLimitSec}], remainingSec, canDefer, speaking: {roomUrl}|null, serverNow, refreshSec}`.
  `stage`: `READY` (phần có đồng hồ, chưa bắt đầu), `RUNNING` (đang làm), `SPEAKING` (đang tới phần Nói), `GRADING` (xong mọi phần, chờ band), `DONE`. Quá hạn cộng ân hạn thì nộp theo nháp ngay tại đây.
- `POST attempts/{id}/steps/{skill}/start` → `{skill, deadlineAt, remainingSec, timeLimitSec, questions, groups, draft}`; gọi lại khi đang làm trả đúng như vậy. `PUT .../steps/{skill}/draft` → `{remainingSec}`. `POST .../steps/{skill}/submit` (body có thể vắng) → trạng thái lượt. Body: phần tự chấm như nộp bài hiện nay `{answers: [...]}`, Viết `{answers: [{questionId, text}]}`.
  Lỗi 409: `placement_step_closed` (chưa tới lượt hoặc đã xong), `attempt_time_up`, `placement_writing_unavailable` (đề phần này không còn câu; dùng cho mọi phần).
- `GET attempts/{id}/speaking` → `{questions, groups}`; chưa tới: 409 `placement_speaking_closed`.
- `POST attempts/{id}/speaking/finish`, `POST attempts/{id}/speaking/defer` → trạng thái lượt. Gọi lại `finish` khi đã xong thì không đổi gì. Sai lúc: 409 `placement_step_closed`.
- `result` có sau khi xong ít nhất một phần tự chấm: band từng phần đã nộp, `pendingSkills`, `manualSkills`; `overallBand` chỉ có khi đủ mọi phần.
- `resume`, `my-live` như cũ.

**Nhân viên**

- `/api/admin/placement/sessions` (`cms.manage`; đọc thêm `placement.grade`, `student.view`): `POST`, `PUT /{id}` `{name, testId, roomUrl, maxUses, expiresAt, skillOrder: [...]}` (`testId` chỉ khi tạo), `GET ?q=&page=`, `GET /{id}`, `GET /{id}/attempts?page=`, `POST /{id}/close`, `PATCH /{id}/room` `{roomUrl}` (thêm `placement.grade`). Dòng: `{id, name, testId, testTitle, url|null, roomUrl, maxUses, usedCount, expiresAt, closedAt, skillOrder, createdAt}`; `url` trống khi không có `cms.manage` hoặc là link tạo trước bản này. Bỏ `/api/admin/placement/links`.
- `grading`: `GET ?sessionId=&skill=&status=WAITING|CLAIMED|GRADED&page=`; dòng: `{attemptId, skill, fullName, phoneMasked, testTitle, sessionId, sessionName, submittedAt, holder, mine, band, gradedAt, inRoom}`. `inRoom`: phần Nói đang tới lượt. Thứ tự: chưa có band trước, trong đó `inRoom` đứng đầu (tới lượt trước đứng trước), rồi giờ nộp. Dòng Nói có từ khi phần Nói tới lượt lần đầu; đã hoãn thì ẩn tới khi tới lượt lại.
- `GET /grading/{id}` chạy được khi chưa có bài Viết (`writing: null`); `speaking: {questions, groups, holder, mine, canGrade, canRelease, band, comment, gradedAt, roomUrl, inRoom}`. Bỏ `invite`, `absent`, `decline`. Lưu band Nói thì phần Nói tự xong.
- `results`: `status` là `IN_PROGRESS`, `GRADING`, `DONE`; dòng, chi tiết có `session: {id, name}|null`; lọc `sessionId`; `GET results/sessions` thay `results/links`. Chi tiết lượt đang làm có `steps`.
- CMS: `skillTimeLimits` ở đề đầu vào IELTS, sửa được từng phần.
- Mọi thao tác ghi của nhân viên ghi nhật ký; nhật ký chỉ ghi có hay không có link phòng.

### 17.6. Web

- Nhân viên: menu còn "Ca thi" (bỏ "Link đầu vào"). Tạo xong hiện link làm bài và nút "Chép link"; danh sách và chi tiết cũng chép được. Thứ tự kỹ năng: danh sách có nút lên, xuống, dùng được bằng bàn phím. Trang ca có danh sách người làm. Màn chấm: nhãn "Đang chờ thi Nói" cho `inRoom`. Nhắc: "Bật phòng chờ của Meet hoặc Zoom để gọi từng người."
- Người làm: thanh tiến trình các phần theo thứ tự; form ghi các phần và số phút. Phần tự chấm dùng lại màn làm bài hiện có, chỉ có câu của phần đó. Màn Nói: đề, "Vào phòng", "Đã thi xong, làm tiếp" (hỏi lại), "Làm phần khác trước". Tự làm mới cả khi tab ẩn ở phần Nói, vì khách đang ở tab phòng họp.
- Giữ các quy tắc máy dùng chung của mục 13, 15.

### 17.7. Test bắt buộc

Làm trọn theo thứ tự mặc định và theo thứ tự khác; sửa thứ tự, thời gian giữa chừng không đổi lượt đang làm; gọi đề, nháp, nộp của phần chưa tới hoặc đã xong bị từ chối; đề các phần sau không lộ; hoãn Nói, bấm nhầm "Đã thi xong"; giáo viên lưu band khi khách đang ở phần Nói; nộp đúng lúc máy chủ tự nộp; nhiều người tranh lượt cuối của ca; đóng ca, hết hạn; link phòng không trả cho lượt của ca khác hay trước lúc tới phần Nói; đường mặc định không đổi; vào lại trên máy khác ở từng chặng; nâng cấp DB có lượt cũ ở mọi trạng thái; trọn luồng trên trình duyệt.

### 17.8. Triển khai

Thay hẳn bản cũ, không chạy song song hai bản: bản cũ không hiểu lượt `stepped`. Quay lui: ngừng xuất bản đề có Viết, Nói trước (mục 15), lượt `stepped` đang dở thì không làm tiếp được ở bản cũ. Link và ca tạo trên staging trước bản này không chép lại được link, tạo ca mới.

## 18. Nghe theo số lần trong ca thi (D-265)

- Ca có `listenLimit` (0–10; 0 = không giới hạn; không gửi khi tạo thì lấy `app.placement.listen-limit`, mặc định 1; không gửi khi sửa thì giữ). Lượt chụp lại lúc bắt đầu. Trống ở lượt cũ: nghe tự do như trước.
- Phần Nghe của ca không kèm link audio trong đề; link ký chỉ trả khi bấm phát.
- `GET attempts/{id}/listening/{groupId}` → `{limit, remaining|null, used, positionMs, active}`. `POST .../play` → `{url, limit, remaining|null, positionMs}`: đang có lần nghe dở thì trả chỗ dở, không tính thêm; hết lần: 403 `play_limit_reached`. `PUT .../progress` `{positionMs, ended}`: vị trí chỉ tiến; tới hết thời lượng thì lần nghe kết thúc. Chỉ dùng được khi phần Nghe đang chạy, đoạn thuộc đúng đề và đúng phần (404 `audio_not_found`).
- Web tự phát khi đoạn chưa nghe lần nào (`used` = 0); lần nghe dở hoặc nghe lại thì bấm. Trình duyệt chặn tự phát: báo "bấm để nghe", không tính thêm lần. Mọi Part dùng chung một thẻ audio, mở quyền phát lúc bấm "Bắt đầu".
- Phát hết một Part: đủ câu thì tự sang Part sau; còn câu trống thì hộp "Còn N câu chưa làm" có "Xem lại" và "Sang Part"; Part cuối mở bảng xem lại để nộp.
- Web báo vị trí mỗi 10 giây khi đang phát, khi tạm dừng, rời trang và khi hết. Tua bằng phím media hay màn khóa bị kéo về chỗ đang nghe.
- Dữ liệu (`V107`, chỉ thêm): `placement_links.listen_limit`, `placement_attempts.listen_limit`, bảng `placement_audio_plays`.
- Giới hạn đã biết: máy khách tự báo vị trí, nên người rành kỹ thuật chặn báo cáo hoặc tải file từ link ký thì nghe lại được.

## 19. Chọn kỹ năng cho ca thi (D-269)

- `SessionInput.skills`: danh sách kỹ năng của ca. Không gửi: tạo thì đủ kỹ năng, sửa thì giữ. Phải có ít nhất một kỹ năng mà đề có câu, không trùng, không lạ; sai thì 400 ở trường `skills`. Gửi đủ mọi kỹ năng đề đang có thì lưu trống (= đủ, kể cả kỹ năng thêm vào đề sau này).
- `SessionRow.skills`: null = đủ kỹ năng.
- Lượt chỉ có các phần được chọn và chụp lại lúc bắt đầu; `placement_attempts.partial` = thiếu ít nhất một kỹ năng mà đề có câu lúc đó.
- Lượt `partial`: chấm xong vẫn `DONE` nhưng `overallBand`, `overallLevel` trống. `Result.partial` và chi tiết ở trang quản trị cho biết điều này. Khóa gợi ý (chỉ học viên) tính trên các kỹ năng đã có điểm, kể cả điểm chấm tay; chưa có điểm nào thì trống.
- Dữ liệu (`V111`, chỉ thêm): `placement_links.skills`, `placement_attempts.partial` mặc định false.
