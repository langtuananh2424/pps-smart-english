# **TÀI LIỆU YÊU CẦU SẢN PHẨM SƠ BỘ (PRD v1.9)**

NỀN TẢNG BÁN KHÓA HỌC & HỆ THỐNG BÀI TẬP THÔNG MINH  
*Dựa trên 24 Nguyên Tắc Vàng Khi Học Tiếng Anh — Chuyên gia Nguyễn Hữu Phúc*

# **1\. THÔNG TIN TỔNG QUAN DỰ ÁN**

* **Tên dự án (Dự kiến):** PPS Smart English (B2C Retail Platform)  
* **Tác giả phương pháp học:** Chuyên gia Nghiên cứu Phát triển & Đào tạo Ngôn ngữ Anh hàng đầu Nguyễn Hữu Phúc.  
* **Đơn vị phát triển:** Nhóm Kỹ thuật & Sản phẩm PPS.  
* **Giai đoạn tài liệu:** Bản PRD sơ bộ (Draft v0.1) — Xác định khung nghiệp vụ, các module chức năng đã thống nhất, phương án kế thừa kiến trúc backend, danh mục câu hỏi chờ quyết định, và định hướng thiết kế giao diện (UI/UX).  
* **Cập nhật v0.2 (2026-11-13):** Theo quyết định D-01..D-20 trong `docs/ba/decisions.md`, chủ dự án cho phép (BQ-14). Mã nhóm mục tiêu đổi sang FR-GOAL cho khớp SRS; FR-TEST dùng cho kiểm tra đầu vào. Đặc tả chi tiết: SRS v1.1.  
* **Cập nhật v0.3 (2026-11-19):** Chuyển hướng thành nền tảng bán khóa học kết hợp LMS theo D-97..D-124 trong `docs/ba/decisions.md`, chủ dự án cho phép: hai loại khóa (tự học, có lớp), nhiều chương trình, giáo viên và trợ giảng, giao bài, điểm danh, học tuần tự; làm web trước, app điện thoại sau. Đặc tả chi tiết: SRS v1.2.  
* **Cập nhật v0.4 (2026-11-19):** Số khóa và các mức thời hạn bán do công ty quyết định, admin cấu hình, không cố định 6 hoặc 12 tháng (D-127, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.4.
* **Cập nhật v0.5 (2026-12-15):** Học viên tự xóa tài khoản dạng soft delete (FR-AUTH-05, D-207, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.8.
* **Cập nhật v0.6 (2026-12-15):** Đăng nhập bằng tên đăng nhập và mật khẩu, email không bắt buộc (FR-AUTH-01, D-208, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.9.
* **Cập nhật v0.7 (2026-12-16):** Nghe ép mở rộng thành Luyện ép cho cả bài Nghe và bài Đọc, làm lại theo phần hoặc cả bài (FR-EX-10, D-210, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.10.
* **Cập nhật v0.8 (2026-12-16):** Thêm bài học theo bước cho bài lý thuyết, không bắt buộc có video (FR-LMS-05, D-216, chủ dự án cho phép). Bản đầu, chủ dự án sẽ chỉnh sau. Đặc tả chi tiết: SRS v1.11.
* **Cập nhật v0.9 (2026-12-16):** Luyện ép chấm từng part và hiện điểm bằng popup; bài Đọc có gợi ý của Cam thay cho danh sách câu sai nhiều (FR-EX-10, D-224, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.12.
* **Cập nhật v1.0 (2026-12-17):** Màn tổng kết Luyện ép nhấn thẳng vào part để làm lại; danh sách câu sai nhiều hiện 3 câu, có nút xem toàn bộ (FR-EX-10, D-225, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.13.
* **Cập nhật v1.1 (2026-12-17):** Unit chia thành phần học linh hoạt, có thẻ từ; gói bán được mở kèm khóa khác; thêm danh mục khóa và gợi ý theo kỹ năng yếu (D-226..D-230, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.14.
* **Cập nhật v1.2 (2026-12-22):** Thêm dạng Clip phản xạ ba bước: viết trả lời dạng chat, tập nói theo kịch bản, nói theo clip (FR-EX-04, D-248, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.19.
* **Cập nhật v1.3 (2026-12-24):** Rà soát theo hệ thống hiện tại: thêm Trang chủ học viên, Huy hiệu, Bảng xếp hạng, Thư viện media, Cài đặt hỗ trợ; bổ sung và sửa các mục đã có quyết định (chủ dự án cho phép). Đặc tả chi tiết: SRS v1.20.
* **Cập nhật v1.4 (2026-12-25):** Kiểm tra đầu vào 4 kỹ năng: khách xem kết quả không cần đăng nhập, Viết và Nói thi theo ca do giáo viên chấm (FR-TEST-01, FR-TEST-02, FR-ADM-06, D-262, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.22.  
* **Cập nhật v1.5 (2026-12-26):** Kiểm tra đầu vào: ca thi gộp link làm bài và link phòng họp; khách làm một mạch bốn kỹ năng theo thứ tự chỉnh được (FR-TEST-01, FR-ADM-06, D-263, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.23.  
* **Cập nhật v1.6 (2026-12-26):** Học viên tô vàng, gạch chân được chữ trong bài đọc khi làm bài IELTS và kiểm tra đầu vào (FR-EX-05, FR-TEST-01, D-264, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.24.
* **Cập nhật v1.7 (2026-12-29):** Đề đầu vào CEFR có Viết, Nói và ca thi như đề IELTS, giáo viên chấm theo %; thêm bảng quy đổi CEFR chung (FR-TEST-01, FR-TEST-02, D-268, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.25.
* **Cập nhật v1.8 (2026-12-30):** Ca thi đầu vào chọn được kỹ năng; ca không đủ kỹ năng của đề thì chỉ trả điểm từng kỹ năng (FR-TEST-01, FR-TEST-02, FR-ADM-06, D-269, chủ dự án cho phép). Đặc tả chi tiết: SRS v1.27.
* **Cập nhật v1.9 (2026-12-31):** Theo D-272 (chủ dự án cho phép): thêm FR-LMS-08 Luyện từ thẻ từ. Đặc tả: SRS v1.28.  

# **2\. TẦM NHÌN SẢN PHẨM & GIÁ TRỊ CỐT LÕI (PRODUCT VISION)**

Hệ thống là nền tảng B2C bán khóa học tiếng Anh trực tuyến, gồm hai loại khóa trên cùng một nền: **khóa tự học** (bài giảng, bài tập, luyện tập, kiểm tra, AI chấm) và **khóa có lớp** (khóa học + LMS: giáo viên, trợ giảng theo dõi, giao bài, dạy online, điểm danh). Khóa có lớp là sản phẩm chính (D-117).

## **2.1. Điểm khác biệt so với LMS trường học hiện tại (pps-education)**

* **Mô hình tổ chức:** pps-education phân cấp **trường → lớp** cho trường liên kết. PPS Smart English phân cấp **khóa học → lớp**: người học đại chúng tự đăng ký, mua khóa; khóa tự học không có lớp, khóa có lớp xếp học viên vào lớp có giáo viên. Chỉ phục vụ khóa online bán trên app/web; không quản lý trung tâm offline hiện có, không bán LMS cho đơn vị khác (D-104).  
* **Trải nghiệm mua hàng & Onboarding:** Luồng đánh giá năng lực nhanh, định hướng mục tiêu cá nhân hóa, trải nghiệm học thử (Freemium), thanh toán trực tuyến thuận tiện.  
* **Giao diện người dùng (UI/UX):** Hiện đại, tinh gọn, thân thiện với nhiều độ tuổi, áp dụng cơ chế Gamification (Streak, XP, Huy hiệu) để duy trì động lực.  
* **Trợ lý AI đa năng:** Không chỉ chấm bài tự luận hay phát âm đơn thuần mà đóng vai trò người dẫn dắt (Scaffolding Mentor) giúp phát triển ý tưởng bài viết.

## **2.2. Lộ trình triển khai 24 Nguyên tắc vàng — Giai đoạn 1 (MVP)**

* **Học từ kết nối (Linking Words) & Từ nối học thuật:** Phương pháp học **Từ kết nối (Linking Words)** giúp tiếp thu từ vựng qua câu chuyện/đoạn văn kết nối nhiều từ liên quan (xem video ngữ cảnh ngắn và làm trắc nghiệm ôn từ vựng); song song đó là nhóm bài tập **Từ nối (Connectives)** rèn luyện liên kết logic trong câu và bài viết.  
* **8 Yếu tố ngữ pháp (8 Grammar Elements):** Nắm vững và áp dụng 8 cấu trúc vào bài viết IELTS để đạt điểm cao, qua bài tập nhận diện cấu trúc, sửa lỗi, xếp khối câu và viết lại câu.  
* **Viết phát triển ý (Idea Development Writing with AI):** Giải quyết triệt để rào cản "bí ý" khi viết thông qua mô hình phỏng vấn dẫn dắt đa tầng (Scaffolding Q\&A), sau đó AI hỗ trợ sửa lỗi ngữ pháp và chấm điểm độ mạch lạc.  
* **Kiến trúc module hóa mở rộng (Extensible Architecture):** Giai đoạn 1 (MVP) tập trung phát triển trước 3 nguyên tắc đầu tiên. Cơ sở dữ liệu và cấu trúc bài học/bài tập được thiết kế module hóa linh hoạt để sẵn sàng mở rộng tuần tự cho 21 nguyên tắc còn lại trong các giai đoạn tiếp theo mà không làm xáo trộn kiến trúc hệ thống.  
* **Sản phẩm bán:** khóa thuộc nhiều chương trình (IELTS, TOEIC…), admin tạo qua giao diện quản trị; mọi chương trình cùng mô hình, khác thang điểm và lộ trình (D-105). Mỗi khóa thuộc một trong hai loại: tự học hoặc có lớp (D-98), bán theo các mức thời hạn do công ty quyết định, admin cấu hình cho từng khóa (D-127). Khóa bán online; một số buổi của lớp có thể học offline (D-106, D-124). Không bán combo tự ghép; một gói bán khóa được mở kèm khóa khác (FR-COM-08). Không hoàn tiền. Chương trình làm trước: BQ-20. Danh mục 6 khóa IELTS và giá tham khảo: `docs/ba/decisions.md` mục 2.  
* **Kiểm tra:** kiểm tra đầu vào miễn phí theo chương trình để xác định level; mỗi khóa có nhiều bài kiểm tra: theo chương và cuối khóa, mua khóa mới được làm (D-118).  
* **Thứ tự làm:** web trước, app điện thoại sau (D-123). Thời điểm đưa vào sử dụng do cấp trên quyết định.

# **3\. CHÂN DUNG NGƯỜI DÙNG MỤC TIÊU (USER PERSONAS)**

* **Nhóm 1 — Học sinh phổ thông (Lớp 6 – 12):** Cần nắm chắc ngữ pháp để làm bài thi ở trường, muốn mở rộng vốn từ kết nối và rèn luyện kỹ năng viết đoạn văn chuẩn chỉ.  
* **Nhóm 2 — Người luyện thi chứng chỉ (IELTS 4.5 \-\> 6.5+, Cambridge):** Thường bị kẹt band điểm do hành văn rời rạc, thiếu từ nối học thuật, bí ý tưởng triển khai bài viết Writing Task 1 & Task 2\.  
* **Nhóm 3 — Sinh viên & Người đi làm mất gốc:** Cần phương pháp học trực quan, ngắn gọn, có thể học linh hoạt mọi lúc mọi nơi trên điện thoại, có trợ lý AI sửa lỗi 24/7.

* **Giáo viên, trợ giảng:** nhân viên hoặc cộng tác viên dạy khóa có lớp; trợ giảng kiêm gia sư kèm 1-1 (D-108, D-111). Cần xem nhanh tiến độ cả lớp, giao bài, điểm danh, sửa điểm AI.  
* **Quản lý đào tạo (giáo vụ):** mở lớp, xếp học viên, phân công người dạy, theo dõi mọi lớp (D-109).

Học viên có thể dưới 18 tuổi; khi đăng ký cần phụ huynh chấp thuận điều khoản (D-114). Không có tài khoản phụ huynh. Nhóm người học ưu tiên theo chương trình làm trước (BQ-20).

# **4\. HÀNH TRÌNH TRẢI NGHIỆM NGƯỜI DÙNG (USER JOURNEYS)**

## **4.1. Luồng Khám phá & Đăng ký (Onboarding & Activation Flow)**

Khách vãng lai vào App/Web \-\> Xem danh mục khóa học \-\> Làm Q&A tư vấn nhu cầu (mục tiêu, thời gian học, kỹ năng yếu) \-\> Đăng ký tài khoản (Google hoặc Email) \-\> Làm kiểm tra đầu vào miễn phí để biết level (hoặc tự chọn trình độ) \-\> Nhận gợi ý khóa theo level và nhu cầu \-\> Trải nghiệm học thử (Freemium: Bài giảng mẫu, không có lượt AI) \-\> Chọn mức thời hạn và mua khóa học / Thanh toán trực tuyến.

## **4.2. Luồng Học tập & Luyện tập Hàng ngày (Daily Learning Loop)**

Vào màn hình Khóa học \-\> Chọn Level (A1, A2, B1...) \-\> Chọn Topic (Consumerism, Environment, Daily Life...) \-\> Học lần lượt các phần của unit, ví dụ Từ vựng \-\> Ngữ pháp \-\> Nghe \-\> Đọc \-\> Viết \-\> Nói. Mỗi phần có thể gồm video, bài học theo bước, thẻ từ và bài tập; unit có thể bỏ bớt phần \-\> Thực hành "Viết phát triển ý": Trả lời câu hỏi gợi mở \-\> Hoàn thiện bài viết \-\> Nhận kết quả chấm điểm & sửa lỗi chi tiết từ AI \-\> Nhận điểm kinh nghiệm (XP), duy trì chuỗi ngày học (Streak). Khóa bật học tuần tự: xong unit trước mới mở unit sau (D-119, D-122).

## **4.3. Luồng học trong lớp (Class Learning Flow)**

Mua khóa có lớp (trên app/web, hoặc qua tư vấn viên và link kích hoạt) \-\> Học ngay phần tự học \-\> Giáo vụ xếp vào lớp \-\> Nhận thông báo lịch học (online có link, offline có giờ) \-\> Học theo buổi, làm bài được giao trước hạn \-\> Xem điểm AI ngay, nhận nhận xét của giáo viên sau \-\> Làm kiểm tra chương \-\> Hết lịch lớp, phần tự học còn đến hết thời hạn mua.

## **4.4. Luồng giảng dạy (Teaching Flow)**

Giáo viên vào danh sách lớp được phân công \-\> Xem tiến độ từng học viên \-\> Giao bài từ nội dung có sẵn của khóa, đặt hạn \-\> Dạy buổi học, điểm danh \-\> Sửa điểm, nhận xét bài nộp \-\> Mở sớm unit khi cần. Kế toán lấy báo cáo số buổi dạy của từng người.

# **5\. ĐẶC TẢ YÊU CẦU CHỨC NĂNG (FUNCTIONAL REQUIREMENTS)**

## **5.1. Phân hệ 1: Tài khoản & Phân quyền (Auth & Profiles)**

* **FR-AUTH-01 (Đăng ký / Đăng nhập):** MVP hỗ trợ đăng nhập nhanh qua Google OAuth2 hoặc tên đăng nhập kèm mật khẩu (tối thiểu 8 ký tự); email không bắt buộc, có email thì đăng nhập bằng email cũng được và dùng để lấy lại mật khẩu; tài khoản không có email nhờ giáo vụ cấp lại mật khẩu tạm (D-208). Apple ID làm trước khi lên App Store; SĐT chưa làm trong MVP. Đăng ký bắt buộc ngày sinh; dưới 18 tuổi cần phụ huynh chấp thuận điều khoản bằng một ô xác nhận (D-114, D-129); nội dung điều khoản chờ pháp chế (BQ-17).  
* **FR-AUTH-02 (Cấp độ tài khoản \- User Tier):**  
  * *Tài khoản Phổ thông (Free/Trial):* Được làm Q&A tư vấn, kiểm tra đầu vào miễn phí, học thử Topic đầu của mỗi khóa; không được cấp lượt AI.  
  * *Tài khoản Khóa học (Paid/Premium):* Mở khóa đầy đủ toàn bộ bài giảng, bài tập, bài thi của khóa đã mua còn hạn và ví lượt AI hằng tuần của khóa. Khóa mở kèm được mở nội dung nhưng không có ví lượt riêng (FR-COM-08).
  * *Nhân sự nội bộ:* Admin, Giám đốc, Kế toán, Nhân viên hỗ trợ, Biên tập viên (Phòng Đào tạo), Giáo viên, Trợ giảng, Quản lý đào tạo; quyền theo phân quyền hybrid (FR-ADM-04).  
* **FR-AUTH-03 (Quản lý Hồ sơ & Mục tiêu):** Lưu trữ trình độ hiện tại, mục tiêu kỳ vọng, thời gian mục tiêu, lịch sử làm bài và thống kê năng lực.
* **FR-AUTH-05 (Tự xóa tài khoản):** Học viên tự xóa tài khoản sau khi gõ lại tên đăng nhập (hoặc email) và mật khẩu. Xóa ngay, không tự khôi phục; dữ liệu học tập và giao dịch được giữ (soft delete), tên đăng nhập và email được dùng lại để đăng ký tài khoản mới. Nhân sự không tự xóa; nhân viên chỉ xem được tài khoản đã xóa (D-207).

## **5.2. Phân hệ 2: Khảo sát mục tiêu, Kiểm tra đầu vào & Điều hướng khóa học (Goal, Placement & Course Navigation Engine)**

* **FR-GOAL-01 (Q&A tư vấn nhu cầu):** Bộ câu hỏi tư vấn xác định mục tiêu, band mong muốn, thời gian học và kỹ năng yếu. Q&A tách khỏi kiểm tra đầu vào: Q&A xác định nhu cầu, kiểm tra đầu vào xác định level. MVP dùng bộ Q&A tạm, Phòng Đào tạo sửa được.  
* **FR-GOAL-02 (Hệ quy chiếu mục tiêu linh hoạt theo khóa học \- Goal Benchmark Framework):**  
  * Mục tiêu được cấu hình đa dạng và linh hoạt tùy theo từng khóa học: Luyện thi chứng chỉ (Band điểm IELTS 5.5, 6.5+; Cambridge KET, PET, FCE); Học sinh phổ thông (Theo Khối lớp 6–12, thi vào 10, ôn thi THPT Quốc gia); Tiếng Anh ứng dụng/giao tiếp (Mất gốc \-\> Tự tin phản xạ, Giao tiếp công sở, Phỏng vấn xin việc). Mục tiêu theo chương trình của khóa, không cố định band IELTS (D-105).  
  * Thiết kế Data Model: Hỗ trợ cấu trúc linh hoạt (target\_type và target\_value) gắn liền với metadata của khóa học, không bị bó cứng vào một hệ quy chiếu đơn lẻ.  
* **FR-GOAL-03 (Điều hướng & Đề xuất khóa học):** Dựa trên level từ kiểm tra đầu vào (hoặc trình độ tự chọn) và nhu cầu từ Q&A, hệ thống đề xuất khóa theo lộ trình, và đề xuất thêm khóa luyện cho kỹ năng còn yếu.  
* **FR-TEST-01 (Kiểm tra đầu vào \- Placement Test):** Có trong MVP, miễn phí. Đề do Phòng Đào tạo soạn, làm theo giao diện mô phỏng thi, có giới hạn thời gian, không tạm dừng. Có dạng IELTS và CEFR, mỗi dạng nhiều đề; người làm chọn dạng rồi chọn đề (D-254). Phần Nghe, Đọc, Ngữ pháp mở cho mọi người, hệ thống chấm ngay. Phần Viết, Nói cần link làm bài của ca thi, giáo viên chấm. Làm một mạch, mặc định Nói → Nghe → Đọc → Viết, thứ tự chỉnh được (D-263); mỗi ca chọn được kỹ năng (D-269). Người làm nhập họ tên, số điện thoại trước khi làm, không cần tài khoản. Số lần làm lại của học viên cấu hình được (D-23, D-262).  
* **FR-TEST-02 (Kết quả kiểm tra đầu vào):** Trả band ước tính từng kỹ năng và level tổng. Khách xem kết quả ngay, không cần đăng nhập, không được gợi ý khóa; với học viên thì lưu vào hồ sơ để gợi ý khóa. Trung tâm xem được kết quả của mọi lượt ở trang quản trị (D-262). Đề CEFR trả trình độ từ Dưới A1 đến C2 theo bảng quy đổi của từng đề hoặc bảng CEFR chung; Viết, Nói giáo viên chấm theo % (D-255, D-268). Ca chỉ chọn một số kỹ năng thì không có band tổng hay trình độ chung (D-269).

## **5.3. Phân hệ 3: Hệ thống bài giảng & Nội dung (Course & Video LMS)**

* **FR-LMS-01 (Cấu trúc phân cấp):** Khóa học được phân tầng chặt chẽ: Level \-\> Topic \-\> Phần học \-\> các mục: bài giảng (`Lesson`, phân loại theo mục đích: Lý thuyết, Từ vựng, Ngữ pháp, Kỹ năng, Chữa bài), thẻ từ, bài tập; unit, chương tạm hiểu là Topic (D-124). Mỗi khóa thuộc một chương trình và một loại (tự học / có lớp). Khóa được xếp theo danh mục, ví dụ Toàn diện, Theo kỹ năng, Bổ trợ.
* **FR-LMS-02 (Trình phát Video Bài giảng):**  
  * Tích hợp trình phát video chất lượng cao (lưu trữ MinIO riêng của dự án hoặc YouTube Embed riêng tư).  
  * Hiển thị phụ đề thông minh (interactive transcript), cho phép bấm vào từ vựng/cụm từ trong phụ đề để xem giải nghĩa, phát âm mẫu và ngữ cảnh sử dụng.  
  * Theo dõi tiến độ xem video (ghi nhận hoàn thành khi xem đạt \>= 80% thời lượng).  
* **FR-LMS-04 (Học tuần tự):** Admin bật/tắt theo khóa. Xong unit trước (xem bài giảng đạt % admin cài, làm xong bài tập, nộp kiểm tra chương) mới mở unit sau; giáo viên được mở sớm cho lớp hoặc từng học viên (D-119, D-122, D-124).
* **FR-LMS-05 (Bài học theo bước):** Bài lý thuyết (ngữ pháp, từ vựng...) dạy bằng chuỗi bước ngắn có tương tác thay cho một trang tài liệu dài: gặp mẫu câu trong tình huống, tự tìm ra quy tắc, xem quy tắc, sửa lỗi, luyện, tự viết câu về mình, xem thẻ ghi nhớ.  
  * Người soạn ghép bài từ các loại bước có sẵn, xem trước ngay như học viên thấy.  
  * Có bước đọc song ngữ Anh – Việt; tài liệu chèn được bảng, có ô để học viên tự điền.  
  * Gợi ý, báo sai và giải thích đều do Cam nói trong bong bóng.
* **FR-LMS-06 (Phần học linh hoạt):** Unit chia thành các phần do người soạn đặt tên, theo kỹ năng (Từ vựng, Ngữ pháp, Nghe, Đọc, Viết, Nói) hoặc theo sách (Lesson 1, Lesson 2...); mọi khóa dùng chung một cấu trúc. Người soạn chọn phần nào có, sắp thứ tự và xen kẽ video, bài học theo bước, thẻ từ, bài tập trong từng phần. Không có cấu trúc bắt buộc: khóa toàn diện dùng nhiều phần, khóa luyện đọc có thể chỉ gồm Từ vựng và Đọc.
* **FR-LMS-07 (Thẻ từ):** Học viên học từ của unit bằng thẻ lật có từ loại, phiên âm, âm thanh, nghĩa và ví dụ, rồi làm bài tập từ vựng.
* **FR-LMS-08 (Luyện từ thẻ từ):** Học xong bộ thẻ từ, học viên luyện ngay các từ đó bằng bài tự sinh: chọn nghĩa, chọn ảnh, nối cặp, nghe chọn từ, xếp chữ, điền từ vào câu. Từ chưa thuộc được hỏi trước và hỏi dễ hơn.

## **5.4. Phân hệ 4: Hệ thống bài tập đa dạng (Exercise Engine)**

Kế thừa các dạng bài từ core engine của pps-education và mở rộng trải nghiệm tương tác:

* **FR-EX-01 (Dạng bài Từ nối & Video từ kết nối):**  
  * *Từ nối (Connectives):* Trắc nghiệm chọn từ nối phù hợp với ngữ cảnh logic (Cause, Effect, Contrast, Addition); nối 2 vế câu bằng từ liên kết thích hợp; viết lại câu sử dụng từ nối cho trước.  
  * *Video từ kết nối (Linking Word Video):* Dạng bài luyện từ vựng — học sinh xem video đọc đoạn văn chứa các từ kết nối ghép thành câu rồi làm trắc nghiệm về các từ trong video (tự chấm).  
* **FR-EX-02 (Dạng bài 8 Yếu tố ngữ pháp):**  
  * *8 yếu tố:* Mệnh đề quan hệ tính ngữ; Câu đảo ngữ; Câu bị động; Chủ ngữ giả; Mệnh đề phân từ; Mệnh đề danh từ; Sử dụng "seem, be likely, tend to"; Các cấu trúc quen thuộc khác. Đây là các cấu trúc áp dụng vào bài viết IELTS, không phải bài luyện từ loại.  
  * *Nhận diện cấu trúc (Structure Identification):* Xác định cấu trúc được dùng trong câu mẫu.  
  * *Tìm và sửa lỗi sai (Spot & Fix):* Xác định và sửa cấu trúc dùng sai trong câu.  
  * *Xếp khối tạo câu (Sentence Building):* Sắp xếp các cụm từ thành câu đúng cấu trúc.  
  * *Viết lại câu (Sentence Rewriting):* Viết lại câu cho trước bằng cấu trúc được yêu cầu.  
* **FR-EX-03 (Cơ chế chấm điểm tức thì):** Chấm tự động cho các bài tập dạng cấu trúc, hiển thị lời giải thích chi tiết vì sao đáp án đó đúng/sai. Mỗi bộ bài có ngưỡng Đạt/Chưa đạt, mặc định 70%, chỉnh được (D-145).  
* **FR-EX-04 (Dạng bài Luyện tập PPS):** 39 dạng bài theo thiết kế Figma, phần lớn kế thừa `pps-education` (trắc nghiệm, điền từ, sắp xếp, đọc hiểu, nghe, viết, nói, **Video phản xạ** kỹ năng Speaking theo mốc thời gian và **Video từ kết nối** luyện từ vựng...). Thêm dạng **Clip phản xạ** (D-248): học viên viết trả lời các câu hỏi của clip dạng chat có Cam chấm, tập nói theo câu trả lời đã viết, rồi xem clip và trả lời bằng giọng nói ở từng mốc. Thêm dạng **Đọc to từ**: học viên đọc từ, hệ thống chấm phát âm (D-240).  
* **FR-EX-05 (Dạng bài IELTS 4 kỹ năng):** Reading, Listening, Writing, Speaking với giao diện thi trên máy; mỗi bài ở chế độ Luyện tập (có Cam gợi ý) hoặc Mô phỏng thi, do người soạn hoặc giáo viên đặt, học viên không chọn (D-155).  
* **FR-EX-06 (Thời gian làm bài):** Thời gian cấu hình theo từng đề / bộ bài tập. Luyện tập được tạm dừng và làm tiếp; kiểm tra và thi không được tạm dừng.  
* **FR-EX-07 (Luyện thêm):** Luyện ngoài lộ trình, không tính tiến độ khóa: ôn lại Topic đã học, thử thách Topic mới (D-152) và làm đề luyện tập soạn riêng theo kỹ năng (D-187, D-188).  
* **FR-EX-08 (Kết quả cuối bài):** Hệ thống lưu toàn bộ quá trình làm bài: đáp án từng câu, đúng hay sai, số lần làm, thời gian làm. Cuối mỗi bài tập thay màn hình hoàn thành đơn giản bằng màn hình kết quả cho học viên biết mình đang ở đâu: số câu đúng, các câu sai nhiều, phần (dạng, chủ điểm ngữ pháp, kỹ năng) còn yếu. Với bài đang áp dụng Luyện ép (chỉ cho biết số câu đúng, không hiện đáp án) thì màn hình kết quả tuân theo quy tắc ẩn đáp án của chế độ đó.  
* **FR-EX-09 (Hồ sơ năng lực học viên):** Tổng hợp từ dữ liệu FR-EX-08 theo từng học viên: điểm mạnh, điểm yếu theo từng kỹ năng (Listening, Reading, Writing, Speaking) và theo dạng bài hoặc chủ điểm; diễn biến theo thời gian; gợi ý cần cải thiện gì. Học viên xem hồ sơ của mình; giáo viên xem hồ sơ học viên trong lớp mình phụ trách (cùng phạm vi phân quyền như bảng tiến độ lớp, FR-CLS-05) để biết lớp yếu ở đâu và tương tác, hỗ trợ đúng chỗ.
* **FR-EX-10 (Luyện ép):** Phương pháp luyện tập cho bài Listening và Reading, làm đi làm lại đến khi đạt, theo kiểu thi, không phải bài kiểm tra.  
  * Người tạo đề bật Luyện ép cho bộ bài. Mọi con số do người tạo đề (hoặc giáo viên khi giao bài) cấu hình, có mặc định: số lần nghe 3 (chỉ bài Nghe), ngưỡng đạt 70% số câu đúng, N = 3, số lần sai để coi là "sai nhiều" = 3.  
  * Bài Nghe: không tua; chỉ nghe lại được sau khi audio phát hết, tính trong số lần nghe. Chế độ Thi: audio tự phát, học viên không thao tác, số lần nghe do người tạo đề đặt. Các chế độ luyện tập khác nghe và tua tự do.  
  * **Chấm từng part:** bài có từ hai part trở lên thì học viên nộp từng part. Nộp xong part nào, popup hiện ngay số câu đúng trên tổng số câu của part đó (ví dụ 8/10) và đạt hay chưa, không cho biết câu nào đúng hay sai và không cho biết đáp án. Popup có hai lựa chọn: **Làm lại phần này** và **Phần tiếp theo**; part chưa đạt có thể để làm lại sau. Bài một part và bài thi vẫn nộp một lần.  
  * Ngưỡng tính theo % số câu đúng, đặt cho cả bài hoặc từng part. Đặt theo part: part đã đạt giữ kết quả; mọi part có ngưỡng đều đạt thì cả bài đạt. Đặt cho cả bài: khi đã nộp đủ mọi part, tính tổng số câu đúng theo lượt mới nhất của từng part. Không có ngưỡng mở unit kế và không chặn học tuần tự.  
  * Bài chỉ tính là đã nộp (bài giao, học tuần tự) khi mọi part đều đã nộp ít nhất một lần.  
  * Ở màn tổng kết, học viên nhấn thẳng vào một part để làm lại part đó (kể cả part đã đạt), hoặc chọn **Làm lại cả bài**, không giới hạn số lần; kết quả đạt không bị mất dù lượt sau thấp hơn.  
  * Bài Nghe: đếm lượt riêng từng part. Cứ sau mỗi N lượt làm của một part, hệ thống hiện danh sách các câu học viên sai nhiều trong part đó và học viên được chọn câu để xem script. Danh sách chỉ hiện 3 câu sai nhiều nhất, có nút xem toàn bộ.  
  * Bài Đọc: không có danh sách câu sai nhiều. Khi học viên làm lại một part có câu đã sai từ số lần đã đặt (mặc định 3), Cam hiện gợi ý soạn sẵn của các câu đó trong bong bóng, không nói gợi ý thuộc câu nào.  

## **5.5. Phân hệ 5: Trợ lý AI & Chấm bài tự động (AI Engine)**

* **FR-AI-01 (Tính năng "Viết phát triển ý" với AI \- Guided Scaffolding):**  
  * *Prompting:* Đưa ra câu hỏi dẫn dắt theo chủ đề của bài học.  
  * *Interactive Q\&A:* Học viên nhập câu trả lời; hệ thống đưa tiếp câu hỏi gợi mở đào sâu (Wh-questions, ví dụ, nguyên nhân).  
  * *Synthesize Draft:* Ghép nối các câu trả lời thô thành một bản nháp đoạn văn có tính liên kết.  
  * *Lịch sử:* Học viên xem lại các bài viết trước và kết quả chấm (D-84).  
* **FR-AI-02 (Chấm bài tự luận AI chuyên sâu):**  
  * Kế thừa logic prompt writing-grading-system-prompt của PPS:  
  * Đánh dấu lỗi ngữ pháp/từ vựng trực tiếp trên câu trả lời gốc (markedAnswer).  
  * Trả về bản sửa lỗi chuẩn xác (correctedAnswer) giữ nguyên ý tưởng gốc của học viên.  
  * Báo cáo phân tích việc sử dụng Từ kết nối và đánh giá độ phát triển mạch lạc của các ý.  
  * Báo cáo các yếu tố trong 8 Yếu tố ngữ pháp đã dùng đúng hoặc sai, kèm gợi ý nâng cấp câu.  
  * Cảnh báo nếu bài viết đi lệch trọng tâm câu hỏi (gateNote).  
* **FR-AI-03 (Chấm phát âm & Luyện nói phản xạ \- Speaking Reflex):**  
  * Thu âm giọng đọc học viên, chuyển giọng nói thành văn bản (Speech-to-Text qua Whisper).  
  * Đánh giá độ phát âm chính xác, độ trôi chảy và mức độ phản xạ theo tiêu chuẩn rubric.  
  * Luyện phản xạ nói: bộ 5–10 câu hỏi ngắn, nghe xong trả lời ngay, đo thời gian phản xạ; cả bộ trừ 1 lượt (D-183, D-198).  
* **FR-AI-04 (Lượt AI theo tuần, theo khóa):**  
  * Mỗi khóa mua riêng còn hạn có ví lượt AI riêng, khóa mở kèm dùng ví của khóa chính, nạp lại đủ mức mỗi 00:00 thứ Hai giờ Việt Nam, lượt thừa không cộng dồn. Học viên thấy "lượt", không thấy token.  
  * Tác vụ AI trong khóa nào trừ ví của khóa đó; hết ví thì trừ pool lượt mua thêm (FR-COM-05); hết cả hai thì mời mua thêm.  
  * Số lượt mỗi tuần của từng khóa và trọng số từng tác vụ: chờ chủ dự án quyết định (BQ-04).  
  * Hệ thống ghi nhận lịch sử tiêu thụ token (ai\_grading\_token\_usage) để tối ưu chi phí vận hành.  
  * Bài viết/nói giáo viên giao trong khóa có lớp không trừ lượt tuần của học viên (D-115); có giới hạn riêng hay không tính lượt: BQ-19.  
* **FR-AI-05 (Chấm phát âm từng từ \- Word Pronunciation):**  
  * Tại popup giải nghĩa từ vựng (FR-LMS-02) hoặc câu Đọc to từ (FR-EX-04), học viên đọc to từ đang học vào mic.  
  * Hệ thống chấm trên máy chủ, không lưu âm thanh, không trừ lượt AI (D-242): cho điểm cả từ và từng âm, chỉ ra âm đọc sai và đọc thành âm nào.  
  * Chấm bằng mô hình nhận dạng âm vị và thuật toán GOP (Goodness of Pronunciation) do dự án tự xây dựng, đối chiếu với chuỗi âm chuẩn của từ.  
* **FR-AI-06 (Cam gợi ý khi luyện tập):** Trợ lý Cam hiện gợi ý theo dạng câu ở chế độ Luyện tập IELTS; gợi ý ưu tiên soạn sẵn.  
* **FR-AI-07 (Trợ lý AI hỏi đáp học tập):** Học viên hỏi Cam về bài học và tiếng Anh.

## **5.6. Phân hệ 6: Thương mại & Quản lý gói học (E-Commerce & Commerce)**

* **FR-COM-01 (Quản lý Gói bán):** Bán từng khóa học (tự học hoặc có lớp) theo các mức thời hạn do admin cấu hình cho từng khóa (D-127), hoặc gói nạp thêm lượt dùng AI (Add-on). Khóa có lớp mua trên app/web hoặc qua tư vấn viên và link kích hoạt; mua xong học được phần tự học ngay, phần lớp theo lịch lớp (D-107, D-110). Không bán combo tự ghép; một gói bán khóa được mở kèm khóa khác (FR-COM-08). Không hoàn tiền.  
* **FR-COM-02 (Thanh toán trực tuyến):** Tạo đơn hàng, thanh toán và tự động kích hoạt ngay sau khi thanh toán thành công. Cổng thanh toán (VietQR / VNPay / MoMo) chưa chốt, chờ Kế toán, làm cuối; trong lúc chờ dùng cổng giả lập và link kích hoạt.  
* **FR-COM-03 (Kích hoạt & Phân quyền nội dung):** Tự động mở khóa các Level/Topic tương ứng trong hồ sơ người dùng ngay khi giao dịch hoàn tất. Khóa mở kèm được mở cùng lúc (FR-COM-08).
* **FR-COM-04 (Kích hoạt bằng link):** Admin tạo link kích hoạt gắn với một gói bán để phục vụ kiểm thử và khuyến mãi, không cần thanh toán. Link có số người dùng tối đa, ngày hết hạn và có thể thu hồi. Người dùng đăng nhập, đã xác thực email, được kích hoạt một lần cho mỗi link và nhận đúng thời hạn, lượt AI của gói.  
* **FR-COM-05 (Gói lượt AI mua thêm):** Các mức 10, 20, 50, 100, 200, 500 lượt, cộng vào pool riêng của tài khoản, không reset theo tuần.  
* **FR-COM-06 (Gia hạn khóa):** Học viên mua lại khóa đang còn hạn để gia hạn. Thời hạn cộng dồn vào hạn đang còn (D-33).  
* **FR-COM-07 (Quản lý sản phẩm và giá):** Admin sửa được tên, giá, thời hạn, lượt/tuần của khóa bán và giá gói lượt; đổi giá không ảnh hưởng đơn đã tạo. Admin cài được khóa mở kèm của từng gói.
* **FR-COM-08 (Khóa mở kèm):** Admin cài khóa mở kèm cho từng gói bán: loại mở sẵn (mua khóa cha được mở các khóa con) và loại học viên chọn (tặng kèm). Khóa mở kèm có hạn bằng khóa chính và dùng chung lượt hằng tuần của khóa chính.

## **5.7. Phân hệ 7: Giữ chân & Gamification (Retention & Engagement)**

* **FR-RET-01 (Chuỗi ngày học liên tục \- Daily Streak):** Đếm số ngày học viên vào học liên tục; gửi thông báo nhắc nhở trước khi chuỗi bị gián đoạn.  
* **FR-RET-02 (Hệ thống Điểm kinh nghiệm \- XP & Level):** Tặng XP khi hoàn thành video, đạt điểm cao trong bài tập, kích thích thăng cấp danh hiệu.  
* **FR-RET-03 (Thông báo đẩy \- Push Notifications):** Nhắc lịch học hàng ngày, thông báo kết quả chấm bài AI hoàn tất, thông báo ưu đãi gói học mới. Học viên bật/tắt thông báo đẩy theo 4 nhóm (D-200).
* **FR-RET-04 (Trang chủ học viên):** Khóa đang học, lộ trình, tối đa 3 việc cần làm hôm nay và lời nhắc của Cam (D-51).
* **FR-RET-05 (Huy hiệu):** Trao huy hiệu theo chuỗi ngày, bài giảng, Topic, bài tập và điểm tuyệt đối.
* **FR-RET-06 (Bảng xếp hạng):** Xếp hạng theo XP trong tuần, toàn hệ thống hoặc trong lớp; học viên được ẩn tên.

## **5.8. Phân hệ 8: Quản trị (Admin)**

* **FR-ADM-01..03:** Quản lý khóa học, bài giảng, ngân hàng câu hỏi, báo cáo (theo SRS).  
* **FR-ADM-04 (Phân quyền hybrid):** Role và quyền lưu trong DB như `pps-education`, cấp thêm hoặc chặn quyền riêng từng người; giao diện và mô tả quyền gọn hơn. Sửa được vai trò; chỉ xóa được vai trò tự tạo chưa gán cho ai (D-222).  
* **FR-ADM-05 (Nhật ký thao tác):** Ghi lại mọi thay đổi của nhân sự nội bộ.  
* **FR-ADM-06 (Đề thi, đề đầu vào, bảng quy đổi band):** Phòng Đào tạo soạn đề và bảng quy đổi trong CMS; tạo ca thi đầu vào, mỗi ca có link làm bài, link phòng họp (D-263) và các kỹ năng được chọn (D-269). Giáo viên chấm Viết, Nói đầu vào (D-262).
* **FR-ADM-08 (Thư viện media):** Kho ảnh, audio, video, link YouTube dùng chung khi soạn bài.

## **5.9. Phân hệ 9: Thi (Exams)**

* **FR-EXAM-01 (Mô phỏng thi IELTS trên máy):** Giao diện thi 4 kỹ năng, không tạm dừng, không gợi ý.  
* **FR-EXAM-02 (Bài kiểm tra của khóa):** Mỗi khóa có nhiều bài kiểm tra do Phòng Đào tạo soạn (không dùng đề sách có bản quyền): kiểm tra chương và kiểm tra cuối khóa (D-118); phải mua khóa mới được làm. Bài cuối khóa mở khi học xong 80% khóa, mặc định không thi lại, cả hai chỉnh được; không cấp chứng nhận (D-30).  
* **FR-EXAM-03 (Quy đổi điểm):** Quy đổi theo thang điểm của chương trình (D-105). Với IELTS: mỗi kỹ năng có điểm %, đổi sang band theo bảng chỉnh được; Writing, Speaking chấm bằng AI và trừ lượt (D-167, D-199).

## **5.10. Phân hệ 10: Hỗ trợ học viên (Support)**

* **FR-SUP-01 (Chatbox Cam):** Cam trả lời câu hỏi đơn giản trước trong chatbox; kênh ngoài: Zalo, hotline.  
* **FR-SUP-02 (Ticket và chat với nhân viên):** Học viên yêu cầu gặp nhân viên thì tạo ticket và chat với nhân viên trong cùng chatbox. Ticket có 3 trạng thái: Mới, Đang xử lý, Đã đóng (D-128, chờ Ban Giám đốc xác nhận).  
* **FR-SUP-03 (Công cụ nhân viên hỗ trợ):** Tra cứu học viên, kích hoạt thủ công, cộng lượt bù, có ghi nhật ký.
* **FR-SUP-04 (Cài đặt hỗ trợ):** Admin nhập giờ làm việc, thời gian phản hồi dự kiến, Zalo, hotline.

## **5.11. Phân hệ 11: Lớp học & Giảng dạy (Classes & Teaching)**

Chỉ áp dụng cho khóa có lớp. Lớp học thuộc một khóa, có ngày bắt đầu riêng (D-120); giáo viên, trợ giảng phụ trách; buổi học nhóm và kèm 1-1, online (link Meet/Zoom) hoặc offline (giờ học); điểm danh tay; giao bài từ nội dung có sẵn của khóa, chấm AI, giáo viên sửa điểm và nhận xét; báo cáo tiến độ, chuyên cần, số buổi dạy cho Kế toán. Đặc tả: SRS Phân hệ 11 (FR-CLS, FR-SES, FR-ASG).

# **6\. YÊU CẦU PHI CHỨC NĂNG & KIẾN TRÚC HỆ THỐNG (NFR & ARCHITECTURE)**

## **6.1. Kiến trúc Kỹ thuật (Technical Architecture)**

* **Backend:** Xây dựng dịch vụ độc lập sử dụng Java 21 \+ Spring Boot 3, kế thừa mô hình phân lớp chuẩn mực (Controller \-\> Service \-\> Repository), cơ chế quản lý version database bằng Flyway, và cơ sở dữ liệu PostgreSQL.  
* **Frontend:**  
  * *Web:* Single Page App React 19 \+ Vite \+ TailwindCSS chuẩn Responsive trên cả Desktop và Mobile Browser.  
  * *Mobile App:* Ứng dụng di động đa nền tảng viết bằng Flutter (iOS & Android), sử dụng chung 100% hệ thống RESTful API từ Backend. Làm sau web khóa tự học, song song với phần khóa có lớp trên web (D-123). Màn quản trị, giáo viên, giáo vụ chỉ có trên web.  
* **Media & Lưu trữ:** Video và file âm thanh học viên nộp được lưu trên MinIO riêng của dự án (truy cập qua S3 API) hoặc nhúng YouTube.  
* **AI Infrastructure:** Tích hợp LLM API qua hàng đợi bất đồng bộ (ReflexGradingQueueService / Worker) để tránh nghẽn thread người dùng khi AI xử lý bài chấm dài.

## **6.2. Tiêu chuẩn Hiệu năng & Bảo mật**

* **Thời gian phản hồi API thông thường:** \<= 200ms.  
* **Thời gian trả kết quả chấm bài AI:** \<= 3–5s (kèm hiệu ứng loading trực quan cho học viên).  
* **Bảo mật toàn diện:** Chuẩn mã hóa HTTPS/TLS, JWT Access Token & Refresh Token, kiểm soát chặt chẽ Rate Limit để ngăn chặn spam API AI.

# **7\. CÁC HẠNG MỤC CHƯA RÕ — CHỜ TRAO ĐỔI VỚI ĐÀO TẠO & GIÁM ĐỐC (OPEN QUESTIONS)**

| STT | Vấn đề / Câu hỏi cần làm rõ | Đơn vị phụ trách | Tác động kỹ thuật & Sản phẩm |
| :---- | :---- | :---- | :---- |
| 1 | **Chi tiết 8 yếu tố ngữ pháp:** Danh sách chính thức 8 yếu tố ngữ pháp theo tài liệu của thầy Phúc là gì? | Phòng Đào tạo | Cấu trúc bảng danh mục trong DB, taxonomy gắn tag câu hỏi và bộ lọc bài tập. |
| 2 | **Cấu trúc Bài test đầu vào:** \[ĐÃ XÁC NHẬN 2026-11-13\] Kiểm tra đầu vào có trong MVP, miễn phí (FR-TEST-01). Cấu trúc đề, số lần làm lại đã chốt (D-23, D-39). Còn chờ: nội dung đề, bảng quy đổi CEFR (D-255). | Phòng Đào tạo | Thiết kế thuật toán chấm điểm và logic phân loại Level tự động. |
| 3 | **Hệ quy chiếu mục tiêu & Phân loại đối tượng:** \[ĐÃ XÁC NHẬN\] Áp dụng hệ quy chiếu mục tiêu linh hoạt gắn với metadata từng khóa học (IELTS/Cambridge, Khối lớp 6–12/THPTQG, Tiếng Anh ứng dụng); thiết kế bảng mục tiêu linh hoạt với target\_type & target\_value. | Ban Giám đốc & Marketing | Định hình giọng văn, thiết kế UI và định hướng kho nội dung ban đầu. |
| 4 | **Mô hình đóng gói & Giá bán chính thức:** \[ĐÃ XÁC NHẬN 2026-11-13\] Bán từng khóa theo các mức thời hạn do công ty quyết định, admin cấu hình (D-127); không combo tự ghép, được mở kèm khóa (D-227), không thuê bao, không hoàn tiền. Giá tham khảo: `docs/ba/decisions.md` mục 2; giá từng mức thời hạn: BQ-01. | Ban Giám đốc | Thiết kế Data Model cho đơn hàng, hóa đơn, thời hạn bản quyền và chu kỳ thanh toán. |
| 5 | **Định mức lượt dùng AI:** \[XÁC NHẬN MỘT PHẦN 2026-11-13\] Lượt cấp theo tuần, theo từng khóa; gói mua thêm 10/20/50/100/200/500 lượt. Còn chờ: số lượt/tuần từng khóa (BQ-04), giá gói mua thêm (BQ-03). | Ban Giám đốc | Thiết kế bảng user\_ai\_quota, logic trừ quota và cảnh báo khi sắp hết lượt. |
| 6 | **Phụ huynh chấp thuận điều khoản (BQ-17):** Cách chấp thuận đã chốt: một ô xác nhận (D-129). Còn chờ: nội dung hai bộ điều khoản. | Pháp chế | Luồng đăng ký, lưu bằng chứng chấp thuận. |
| 7 | **Luyện tập mới (BQ-18):** Hạn giao đặc tả phần luyện tập mới (D-116). | Phòng Đào tạo | Phạm vi khóa có lớp. |
| 8 | **Lượt AI bài được giao (BQ-19):** Có tính lượt không; nếu có, mức bao nhiêu. | Ban Giám đốc | Chi phí AI khóa có lớp. |
| 9 | **Chương trình làm trước (BQ-20):** Chương trình nào, ai cung cấp thang điểm, lộ trình; xác nhận unit = Topic (D-124). | Ban Giám đốc, Phòng Đào tạo | Thang điểm, kiểm tra đầu vào, gợi ý khóa, học tuần tự. |

# **8\. QUYẾT ĐỊNH & ĐỀ XUẤT VỀ THIẾT KẾ GIAO DIỆN (UI/UX DESIGN DIRECTION)**

Khác biệt hoàn toàn với giao diện ERP/quản lý nội bộ trường học nhiều bảng biểu và nút bấm phức tạp, App bán lẻ hướng đến đại chúng cần sự thanh thoát, tập trung vào việc học và tạo cảm giác tiến bộ rõ rệt.

**Cập nhật v0.2:** Giao diện theo file Figma của dự án. Màu, bo góc, đổ bóng lấy từ token Figma và phông chữ là Nunito; các mục 8.2 và 8.3 dưới đây chỉ còn giá trị tham khảo. Dữ liệu trong Figma là dữ liệu mẫu.

## **8.1. Phong cách thiết kế (Design Style & Aesthetic)**

* **Phong cách chủ đạo:** Modern EdTech & Clean Minimalism (Hiện đại, tối giản, thông thoáng, kết hợp các yếu tố tương tác thân thiện như Duolingo/MasterClass/Notion).  
* **Định hướng đa lứa tuổi:**  
  * Tránh hai thái cực: Không quá hoạt họa, trẻ con (khiến người lớn cảm thấy không nghiêm túc) và không quá hàn lâm, khô cứng (khiến học sinh phổ thông cảm thấy áp lực).  
  * Giải pháp: Sử dụng các khối thẻ bo góc mềm mại, icon minh họa dạng phẳng hiện đại (Flat/Duotone Icons), đồ họa vector tinh tế, và khoảng trắng (white space) rộng rãi để người học không bị mỏi mắt.

## **8.2. Bảng màu nhận diện (Color Palette)**

* **Bảng màu chính thức được chọn:** Phương án 1 — "Sunset Coral & Warm Amber" (Đỏ San Hô Ấm & Hổ Phách).  
* **Lý do lựa chọn:** Đa dụng, tiếp cận tự nhiên đa lứa tuổi (từ học sinh phổ thông đến người lớn), đáp ứng sở thích gam màu nóng của Ban Giám đốc nhưng không gây chói mắt hay xung đột với các màu trạng thái hệ thống.  
* **Bảng mã màu chi tiết:**  
  * **Primary Brand / CTA Color:** Đỏ San Hô Ấm (Sunset Coral) \#E05638 (hoặc \#FF7A59 theo bản sắc PPS) — Dùng cho các nút hành động chính (Bắt đầu học, Tiếp tục bài học, Mua khóa học), tab điều hướng active.  
  * **Secondary / Energy Color:** Cam Hổ Phách (Warm Amber / Gold) \#F59E0B (hoặc \#F4B740) — Dùng cho ngọn lửa chuỗi ngày học liên tục (Streak), huy hiệu sao và cấp độ.  
  * **Highlight Accent:** Vàng Nắng \#FBBF24 — Dùng cho các chi tiết thành tích xuất sắc, tag nổi bật.  
  * **Background Canvas:** Nền ngà dịu mắt (Warm Ivory Canvas) \#FAF8F6 — Giảm mỏi mắt khi học lâu, tạo cảm giác như trang giấy ấm áp.  
  * **Typography / Contrast:** Xanh đen mực viết (Deep Ink Navy) \#1E2A45 / \#1F2937 — Đảm bảo độ tương phản cao, rõ ràng, dễ đọc trên mọi thiết bị.  
  * **Semantic Feedback:** Xanh lá thành công \#16A34A, Đỏ lỗi sai \#DC2626 (tách biệt rõ với màu thương hiệu san hô), Tím gợi ý AI \#7C3AED.  
* **Quy tắc thiết kế UI đi kèm:**  
  * Áp dụng tỷ lệ 60-30-10: 60% Nền trung tính dịu mắt, 30% Thẻ bài học trắng tinh khiết \#FFFFFF kèm viền mảnh, 10% Điểm nhấn màu nóng.  
  * Bo góc 20px (Squircle) cho toàn bộ thẻ và nút bấm để tạo cảm giác thân thiện, mềm mại.

## **8.3. Kiểu chữ (Typography)**

* **Font chữ hệ thống:** Inter hoặc Plus Jakarta Sans (kết hợp Be Vietnam Pro cho tiếng Việt).  
* **Đặc điểm:** Font hình học không chân hiện đại, độ cao chữ lớn (x-height cao), đọc rõ ràng trên cả màn hình điện thoại 5 inch lẫn máy tính 27 inch.  
* **Phân cấp cỡ chữ (Type Scale):**  
  * Tiêu đề màn hình (Headings): 24px – 28px (Bold).  
  * Tiêu đề bài học / Topic: 18px – 20px (Semi-bold).  
  * Nội dung câu hỏi & bài giảng (Body Text): Tối thiểu 16px (Line height 1.6) để học viên đọc bài dài không bị mỏi mắt.  
  * Chú thích & từ loại (Tags / Labels): 12px – 13px (Medium / Uppercase).

## **8.4. Bố cục & Các thành phần giao diện đặc trưng**

* **Trình phát Video tương tác:** Video nằm ở nửa trên; phụ đề và danh sách từ vựng/từ nối xuất hiện đồng bộ ở nửa dưới. Chạm vào bất kỳ cụm từ nối nào trên phụ đề sẽ tự động dừng video 3 giây và mở popup giải nghĩa nhanh.  
* **Khu vực làm bài "Viết phát triển ý":**  
  * Trên Web: Bố cục 2 cột (Split-view). Cột trái là Trợ lý AI phỏng vấn gợi ý từng câu hỏi nhỏ; Cột phải là bài viết hoàn chỉnh đang được tạo lập dần theo thời gian thực.  
  * Trên Mobile: Dạng luồng hội thoại trượt mượt mà (Chat-like conversational interface), kết thúc bằng màn hình xem toàn bài trước khi gửi chấm.  
* **Màn hình Kết quả chấm bài AI:** Hiển thị điểm số tổng quan theo hình tròn trực quan. Phần bài viết có chế độ xem trước/sau (Before & After): Học viên có thể chạm để xem sự khác biệt giữa câu gốc của mình và câu chuẩn ngữ pháp do AI hiệu đính.  
* **Các tương tác vi mô (Micro-interactions):** Hiệu ứng rung nhẹ (Haptic feedback) khi chọn đáp án đúng trên điện thoại. Hiệu ứng văng hoa giấy (Confetti) nhỏ khi kết thúc chuỗi bài tập hoặc duy trì Streak thành công.

