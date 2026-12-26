# Đặc tả: liên kết trường, cấp tài khoản và xếp lớp hàng loạt

Mã yêu cầu: FR-CLS-08, FR-AUTH-04. Quyết định: D-206 (chủ dự án duyệt 12/12/2026). Tham chiếu: FR-AUTH-01 (ngày sinh, chấp thuận), FR-CLS-03 (xếp lớp), FR-ADM-05 (nhật ký), D-195 (nhập hàng loạt).

## 1. Bối cảnh

Trung tâm từng chạy mô hình liên kết trường trên `pps-education`: nhân sự tự tạo tài khoản và xếp lớp cho học viên, học viên chỉ nhận tài khoản là vào học. Luồng hiện có (tự đăng ký, mua hoặc dùng link kích hoạt, chờ xếp lớp) bắt học viên làm nhiều bước. FR-CLS-08 cho giáo vụ làm hết các bước đó thay học viên.

## 2. Tác nhân và quyền

| Tác nhân | Quyền | Việc |
|---|---|---|
| Giáo vụ (Quản lý đào tạo), Admin | `student.provision` và `class.manage` | Nhập danh sách, thêm từng người, cấp lại thông tin đăng nhập |
| Học viên trường liên kết | `learn.access` (role STUDENT) | Thiết lập tài khoản lần đầu rồi học |

API `/api/admin/student-accounts/**` kiểm `student.provision`. Màn nằm trong khu Giáo vụ nên cần thêm `class.manage` để vào khu. Quyền mới cấp mặc định cho ADMIN và TRAINING_MANAGER.

## 3. Luồng chính (giáo vụ)

1. Mở Giáo vụ → Nhập học viên.
2. Chọn khóa, hạn học, lớp (không bắt buộc, chỉ khóa có lớp), cách giao thông tin đăng nhập.
3. Tải file mẫu, điền rồi tải lên; hoặc chuyển sang tab "Thêm một học viên" và điền form.
4. Xem trước: bảng từng dòng với trạng thái **Tạo mới**, **Dùng tài khoản có sẵn**, **Không thay đổi** hoặc **Lỗi** kèm lý do. Chưa ghi gì.
5. Xác nhận. Kết quả: số tạo mới, dùng lại, xếp lớp, bỏ qua. Với mật khẩu tạm: bảng mật khẩu hiện một lần và nút tải file CSV; rời trang là mất.

Luồng lỗi:

- File không phải xlsx, hỏng, quá 2 MB, quá 500 dòng: từ chối cả file, nói rõ giới hạn.
- Có dòng lỗi và chế độ "tất cả hoặc không": không ghi gì, giữ bảng xem trước để sửa file.
- Lớp không đủ chỗ cho số học viên cần xếp: lỗi cả lô, nói còn bao nhiêu chỗ.
- Hai giáo vụ cùng ghi vào một lớp: khóa dòng lớp, người sau nhận lỗi đủ sĩ số nếu hết chỗ.

## 4. Dữ liệu vào

File mẫu `mau-nhap-hoc-vien.xlsx`, sheet "Học viên", dòng đầu là tiêu đề:

| Cột | Bắt buộc | Kiểm |
|---|---|---|
| Email | Có | Đúng định dạng, tối đa 255 ký tự, không trùng trong file (không phân biệt hoa thường) |
| Họ và tên | Có với tài khoản mới | Tối đa 100 ký tự |
| Ngày sinh | Không | dd/mm/yyyy hoặc ô ngày của Excel; không ở tương lai, không quá 120 tuổi |

Thông số lô: khóa (bắt buộc), hạn học (ngày, sau hôm nay, tối đa 5 năm), lớp (không bắt buộc), cách giao (`INVITE` mặc định, `TEMP_PASSWORD`), chế độ (`ALL_OR_NOTHING` mặc định, `SKIP_INVALID`), cấp lại thông tin cho tài khoản chưa thiết lập (mặc định tắt).

## 5. Luật ghi

- **Tài khoản:** email chưa có thì tạo học viên (role STUDENT) ở trạng thái chờ thiết lập, ghi ngày sinh nếu có, tên hiển thị là họ tên. Email đã có: tài khoản học viên thì dùng lại, không đổi mật khẩu hay tên; tài khoản nhân sự hoặc bị khóa thì lỗi dòng.
- **Quyền học:** hạn mới = max(hạn hiện có, cuối ngày đã chọn theo giờ Việt Nam). Đang vô thời hạn thì giữ. Không có đơn hàng, không cộng pool lượt AI; ví tuần của khóa tính như mọi quyền học khác.
- **Lớp:** lớp phải thuộc khóa, đang mở. Đã ở đúng lớp đó thì bỏ qua; đang học lớp khác cùng khóa thì lỗi dòng (dùng chức năng chuyển lớp). Xếp lớp ghi lịch sử và gửi thông báo như FR-CLS-03.
- **Không thay đổi:** tài khoản có sẵn, hạn đã đủ và đã ở lớp: dòng báo Không thay đổi; chạy lại cùng file không ghi gì thêm.
- **Transaction:** cả lô ghi trong một transaction. Xác nhận kiểm lại toàn bộ như xem trước rồi mới ghi.

## 6. Giao thông tin đăng nhập

| | Email mời (mặc định) | Mật khẩu tạm |
|---|---|---|
| Ai thấy bí mật | Chỉ chủ hộp thư | Giáo vụ (một lần) và người được giao file |
| Lưu trên máy chủ | Băm token | Băm BCrypt mật khẩu |
| Hạn | Link 7 ngày, dùng một lần | 14 ngày nếu chưa thiết lập |
| Phù hợp | Học viên hoặc phụ huynh có email dùng thật | Trường phát giấy, học viên chưa có email dùng được |

Chọn email mời làm mặc định vì nhân sự không bao giờ cầm mật khẩu của học viên, và file mật khẩu không bị chuyển qua Zalo hay in ra rồi để quên. Mật khẩu tạm vẫn cần cho trường không dùng email: 10 ký tự từ bảng chữ đã bỏ ký tự dễ nhầm (0/O, 1/l/I), sinh bằng `SecureRandom`, chỉ có trong body trả về của lần xác nhận đó, không ghi nhật ký, không ghi log. File CSV dựng ở trình duyệt.

Cấp lại: nhập lại với tùy chọn "Cấp lại thông tin đăng nhập" áp cho tài khoản do giáo vụ cấp mà chưa thiết lập: sinh mật khẩu tạm mới hoặc gửi link mời mới, thông tin cũ mất hiệu lực.

## 7. Thiết lập tài khoản lần đầu (FR-AUTH-04)

- Đăng nhập bằng mật khẩu tạm: phản hồi đăng nhập có `setupRequired: true`; web chuyển thẳng tới `/thiet-lap-tai-khoan`. Mật khẩu tạm hết hạn: 403 `temp_password_expired`.
- Link mời: `/thiet-lap-tai-khoan?token=...`; xong thì đăng nhập luôn và đánh dấu email đã xác thực.
- Màn gồm: mật khẩu mới (hiện/ẩn, báo độ mạnh, tối thiểu 8 ký tự, khác mật khẩu tạm), ngày sinh (điền sẵn), ô chấp thuận theo tuổi (dưới 18: "Phụ huynh đã đọc và đồng ý"; từ 18: điều khoản thường).
- Trong lúc chờ: API khu Học viên trả 403 `account_setup_required`; các API tài khoản (`/api/auth/*`, hồ sơ cơ bản) vẫn gọi được để web hiện màn thiết lập.
- Xong: lưu mật khẩu mới, ngày sinh, phiên bản điều khoản, thời điểm chấp thuận; bỏ trạng thái chờ; thu hồi các phiên khác.

## 8. Người dưới 18 tuổi

FR-AUTH-01 yêu cầu phụ huynh chấp thuận trước khi tạo tài khoản. Tài khoản liên kết trường được tạo theo thỏa thuận giữa trung tâm và trường nhưng **không dùng được** cho đến khi phụ huynh tick chấp thuận ở màn thiết lập; bằng chứng lưu như đăng ký thường (ngày sinh, phiên bản `minor-1`, thời điểm). Giáo vụ không tick thay. Pháp chế cần xác nhận cách này theo NFR-SEC-06 và Nghị định 13/2023.

## 9. Nhật ký

Mỗi lô một dòng `STUDENT_PROVISION`, đối tượng `COURSE`: lớp, hạn, cách giao, chế độ, số tạo mới, dùng lại, xếp lớp, cấp lại, danh sách id học viên. Không chứa mật khẩu hay token. Mỗi lần xếp lớp có thêm dòng `CLASS_MEMBER_ASSIGN` như FR-CLS-03.

## 10. API

| Phương thức | Đường dẫn | Ghi chú |
|---|---|---|
| GET | `/api/admin/student-accounts/template.xlsx` | File mẫu |
| GET | `/api/admin/student-accounts/courses` | Khóa đang bán để chọn |
| POST | `/api/admin/student-accounts/preview` | multipart `file`; trả các dòng đã đọc, chưa kiểm theo lô |
| POST | `/api/admin/student-accounts/check` | JSON lô + dòng; trả trạng thái từng dòng, không ghi |
| POST | `/api/admin/student-accounts` | JSON lô + dòng; có lớp thì cần thêm `class.manage`. Ghi được: 201 kèm kết quả và mật khẩu tạm (nếu có). Dữ liệu đổi từ lần kiểm khiến không ghi được: 200, `written: false`, kèm lỗi từng dòng |
| GET | `/api/auth/setup` | Thông tin điền sẵn cho học viên đang đăng nhập bằng mật khẩu tạm |
| POST | `/api/auth/setup` | Học viên đã đăng nhập hoàn tất thiết lập |
| POST | `/api/auth/setup/invite/info` | Token trong body; trả email, tên, ngày sinh để điền sẵn |
| POST | `/api/auth/setup/invite` | Hoàn tất thiết lập bằng token link mời, trả phiên đăng nhập |

Màn web: giáo vụ `/giao-vu/nhap-hoc-vien` (cần `student.provision`); học viên `/thiet-lap-tai-khoan` (mở bằng link mời `?token=` hoặc tự chuyển tới sau khi đăng nhập bằng mật khẩu tạm).

## 11. Chưa làm

- Đăng nhập bằng tên đăng nhập hoặc số điện thoại: email vẫn bắt buộc.
- Hoàn tác cả lô: rút lớp, khóa tài khoản từng người bằng chức năng sẵn có.
- Danh sách lịch sử các lô trên màn: xem ở Nhật ký thao tác.
