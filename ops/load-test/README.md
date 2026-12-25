# Kiểm tra chịu tải

Chạy từ gốc repo bằng Bash, Docker Compose v2 và OpenSSL. Mỗi lệnh tạo project và database riêng có tiền tố `pps-load-`, sinh mật khẩu thử trong bộ nhớ, khởi tạo dữ liệu tổng hợp rồi dọn project, volume và image backend vừa build khi thoát. Lần chạy đầu cần vài phút để build và khởi động stack. Image `grafana/k6:1.4.0` chạy cùng network namespace với backend thử. [Tài liệu chạy k6](https://grafana.com/docs/k6/latest/get-started/running-k6/)

```bash
bash ops/load-test/run.sh smoke
AI_MAX_PENDING=1500 bash ops/load-test/run.sh full burst
MIX_WEIGHTS="$APPROVED_MIX_WEIGHTS" bash ops/load-test/run.sh full mixed
```

`smoke` chạy cả hai kịch bản với 3 học viên, dưới một phút tính từ lúc bắt đầu đo sau khi dựng stack. `full` mặc định chạy cả hai, có thể chọn riêng `mixed` hoặc `burst`. Nếu lần chạy bị ngắt cứng, đối chiếu nhãn `com.docker.compose.project` của container, network, volume và image với tên project thử mà script đã in trước khi dọn thủ công.

## Cấu hình đích và tải

- `BASE_URL` mặc định là `http://localhost:8080` trong container đo. Để đo qua proxy HTTPS trỏ vào chính stack thử, đặt `LT_PORT` là cổng loopback mà proxy chuyển tiếp, `BASE_URL` là origin HTTPS thử, `ALLOW_REMOTE=1` và `PRODUCTION_HOSTS` là danh sách hostname production đầy đủ, cách nhau bằng dấu phẩy. Script chặn các domain đó và tên miền con. k6 kiểm tra mã khóa ngẫu nhiên của database mới trước khi gửi tài khoản thử và từ chối redirect.
- `mixed` tăng từ 0 tới 1.000 người đồng thời và giữ 1.000 trong 5 phút. Mỗi người đăng nhập lần đầu rồi phát khoảng một request mỗi 10 giây. `MIX_WEIGHTS` gồm bốn số nguyên dương theo thứ tự trang chủ, danh mục, lộ trình và làm bài. Một lượt làm bài gồm mở, lưu nháp, nộp trắc nghiệm. Mục 1.2 của thiết kế ghi nhịp request và tỷ lệ tác vụ video, viết, nói. Cần chốt riêng tỷ lệ của bốn luồng này trước khi chạy full.
- `burst` mở sẵn phiên viết cho 50 lớp × 30 học viên trong 8 phút chuẩn bị, rồi bắt đầu gửi cả 1.500 bài trong cùng cửa sổ một giây. Kịch bản kiểm tra điểm ở màn bài giao. Stack luôn dùng `AI_PROVIDER=fake`. Kết quả chỉ phản ánh luồng nộp, hàng đợi và công bố điểm với chấm giả, chưa chứng minh công suất chấm thật.
- Backend giới hạn đăng nhập 25 lần/phút/IP và các thao tác chấm 5 lần/phút/học viên. Mỗi học viên dùng một IP mô phỏng qua `X-Real-IP`. Khi đo qua proxy riêng của stack thử, kiểm tra proxy có chuyển tiếp IP mô phỏng từ máy phát tải đã xác thực hay gộp mọi request về một IP. Phản hồi 429 tính là lỗi. `AI_MAX_PENDING` mặc định 200 và `AI_CONCURRENCY` mặc định 10. Ghi lại giá trị thực tế, nhất là khi nâng `AI_MAX_PENDING` cho lần đo 1.500 lượt nộp dồn.

## Đọc kết quả

- k6 trả mã lỗi khi vi phạm ngưỡng. `request_errors` đếm cả HTTP sai và phản hồi sai hợp đồng, yêu cầu dưới 1%. Với `full mixed`, đọc `learner_api_ms{phase:peak}` trên các API tra cứu và nộp trắc nghiệm trong 5 phút ở 1.000 người. Trung bình ≤ 200 ms theo SRS 5.1 và p95 ≤ 200 ms theo mục Giám sát. Đăng nhập, mở và lưu nháp vẫn tính vào tỷ lệ lỗi. Smoke kiểm tra luồng và lỗi, bỏ ngưỡng độ trễ.
- Với `full burst`, cả hai counter `writing_submitted` và `writing_scored` phải đạt 1.500. `writing_to_score_ms` tính từ lúc bắt đầu gửi đến lúc đọc được điểm. Bài chấm sau thời hạn chung 30 phút kể từ lúc phát lệnh nộp sẽ thiếu trong counter. Chỉ so sánh thời gian khi đủ cả 1.500 điểm.
- Khi ghi kết quả, ghi cấu hình máy, phiên bản code, tỷ lệ luồng và cấu hình hàng đợi. Ghi nhận giới hạn của máy phát tải nếu máy đó cạn CPU, RAM hoặc kết nối.

| Ngày / phiên bản | Môi trường / cấu hình | Chế độ | CCU | API TB / p95 (ms) | Lỗi (%) | Bài nộp / có điểm | Lâu nhất đến điểm | Kết quả |
|---|---|---|---|---|---|---|---|---|
| | | | | | | | | |

Kiểm tra logic cục bộ bằng `bash ops/load-test/test.sh` và `node --test ops/load-test/plan.test.mjs`.
