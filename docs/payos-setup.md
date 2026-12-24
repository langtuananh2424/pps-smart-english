# Thiết lập payOS

1. Đăng nhập [my.payos.vn](https://my.payos.vn), tạo kênh thanh toán cho staging và liên kết tài khoản ngân hàng. Lấy Client ID, API Key và Checksum Key của kênh.
2. Đặt các biến bên dưới cho backend rồi khởi động lại. Giữ khóa thật trong cấu hình riêng của server.

```dotenv
PAYMENT_PROVIDER=payos
PAYOS_ENABLED=true
PAYOS_CLIENT_ID=
PAYOS_API_KEY=
PAYOS_CHECKSUM_KEY=
PAYOS_RETURN_URL=https://<domain>/don-hang
PAYOS_CANCEL_URL=https://<domain>/don-hang
PAYMENT_FAKE_ENABLED=false
```

3. Trong kênh thanh toán, khai báo webhook `https://<domain>/api/payments/webhook/payos` rồi xác nhận. payOS gửi một giao dịch mẫu để kiểm tra URL.
4. Tạo đơn giá trị nhỏ trên staging. Kiểm tra QR, số tiền và nội dung chuyển khoản trước khi quét bằng ứng dụng ngân hàng. Sau khi chuyển khoản, kiểm tra đơn chuyển sang đã thanh toán và quyền học hoặc lượt chấm được cấp đúng một lần.
5. Để quay lại cổng giả trên staging, đặt `PAYMENT_PROVIDER=fake`, `PAYMENT_FAKE_ENABLED=true`, điền `PAYMENT_FAKE_SECRET` rồi khởi động lại. Giữ `PAYOS_ENABLED=true` và cấu hình payOS trong thời gian còn giao dịch cần ghi nhận. Sau đó có thể đặt `PAYOS_ENABLED=false`.

Timeout mặc định là 5 giây khi kết nối và 10 giây cho mỗi yêu cầu. Lượt đối soát chạy cách nhau một phút, xử lý tối đa 10 đơn mỗi lượt và xét đơn đã hết hạn trong 24 giờ. Có thể đổi các giá trị trong `.env.example`.

[Tài liệu API và webhook của payOS](https://payos.vn/docs/api/)
