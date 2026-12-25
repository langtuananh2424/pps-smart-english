# **ĐẶC TẢ YÊU CẦU PHẦN MỀM (SRS v1.20)**

# **DỰ ÁN: NỀN TẢNG BÁN KHÓA HỌC & HỆ THỐNG BÀI TẬP THÔNG MINH (B2C)**

Dựa trên Phương pháp 24 Nguyên tắc vàng khi học Tiếng Anh — Chuyên gia Nguyễn Hữu Phúc

**Lịch sử thay đổi**

| Phiên bản | Ngày | Nội dung |
| :---- | :---- | :---- |
| v1.0 | — | Bản đầu. |
| v1.1 | 2026-11-13 | Cập nhật theo quyết định D-01..D-20 trong `docs/ba/decisions.md` (chủ dự án cho phép, BQ-14): 6 khóa IELTS, kiểm tra đầu vào trong MVP, lượt AI theo tuần theo khóa, bài thi khóa, hỗ trợ học viên, phân quyền hybrid, app Flutter làm song song, MinIO, công nghệ đã chốt. Chi tiết luồng: `docs/ba/use-cases.md`. |
| v1.2 | 2026-11-19 | Cập nhật theo D-97..D-124 (chủ dự án cho phép): hai loại khóa (tự học, có lớp), nhiều chương trình, học tuần tự, nhiều bài kiểm tra mỗi khóa, Phân hệ 11 Lớp học & Giảng dạy, ngày sinh và chấp thuận điều khoản khi đăng ký, web trước app sau. Mô hình dữ liệu đề xuất: `docs/ba/lms-model.md`. |
| v1.3 | 2026-12-01 | Thêm FR-ADM-07 Quản lý tài khoản (khóa/mở khóa, chủ dự án cho phép, D-184). |
| v1.3 | 2026-11-19 | Đồng bộ D-94: FR-AUTH-02 thêm Refresh Token trong body cho app mobile. D-125: app mobile dùng SQLite lưu tạm dữ liệu trên máy (2.1). |
| v1.4 | 2026-11-19 | D-127 (chủ dự án cho phép): số khóa và các mức thời hạn do công ty quyết định, admin cấu hình, không cố định 6 hoặc 12 tháng (mục 1, FR-COM-01). |
| v1.5 | 2026-11-23 | D-133..D-138 (chủ dự án cho phép): soạn câu hỏi giàu định dạng bằng TipTap, ảnh và âm thanh trong câu hỏi, nhóm câu, FR-EX-08 (kết quả cuối bài), FR-EX-09 (hồ sơ năng lực), FR-EX-10 (Nghe ép). Mọi con số nghiệp vụ cấu hình được. Thiết kế dữ liệu: `docs/ba/question-data-design.md`. |
| v1.6 | 2026-12-11 | D-205 (chủ dự án cho phép): FR-ADM-02 nhập lại không cập nhật câu đã có lượt làm, sửa câu đó qua soạn tay. |
| v1.7 | 2026-12-12 | D-206 (chủ dự án cho phép): mô hình liên kết trường. FR-CLS-08 giáo vụ cấp tài khoản, cấp khóa có hạn và xếp lớp hàng loạt từ Excel hoặc từng người; FR-AUTH-04 thiết lập tài khoản lần đầu (đổi mật khẩu, chấp thuận điều khoản). Chi tiết: `docs/ba/partner-school-spec.md`. |
| v1.8 | 2026-12-15 | D-207 (chủ dự án cho phép): FR-AUTH-05 học viên tự xóa tài khoản (soft delete); FR-ADM-07 hiển thị tài khoản đã xóa ở dạng chỉ xem. |
| v1.9 | 2026-12-15 | D-208 (chủ dự án cho phép): đăng nhập bằng tên đăng nhập và mật khẩu, email không bắt buộc (FR-AUTH-01, FR-AUTH-02, FR-AUTH-04, FR-AUTH-05); giáo vụ nhập học viên theo tên đăng nhập và cấp lại mật khẩu tạm (FR-CLS-08); tìm tài khoản theo tên đăng nhập (FR-ADM-07). |
| v1.10 | 2026-12-16 | D-210 (chủ dự án cho phép): FR-EX-10 đổi Nghe ép thành Luyện ép, dùng cho bài Nghe và bài Đọc, làm lại phần đã chọn hoặc cả bài, giữ kết quả phần đã đạt; FR-EX-08 đổi tên theo. |
| v1.11 | 2026-12-16 | D-216 (chủ dự án cho phép): thêm FR-LMS-05 Bài học theo bước, bản đầu, chủ dự án sẽ chỉnh sau. Phần chưa chốt: BQ-23. |
| v1.12 | 2026-12-16 | D-224 (chủ dự án cho phép): FR-EX-10 Luyện ép chấm từng part, hiện điểm bằng popup, đã nộp khi đủ mọi part; bài Đọc dùng gợi ý Cam thay danh sách câu sai nhiều; FR-EX-08 ghi rõ theo. |
| v1.13 | 2026-12-17 | D-225 (chủ dự án cho phép): FR-EX-10 màn tổng kết Luyện ép nhấn thẳng vào part để làm lại, bỏ bước chọn nhiều part; danh sách câu sai nhiều hiện 3 câu, có nút xem toàn bộ. |
| v1.14 | 2026-12-17 | D-226..D-230 (chủ dự án cho phép): thêm FR-LMS-06 Phần học linh hoạt, FR-LMS-07 Thẻ từ, FR-COM-08 Khóa mở kèm; sửa FR-LMS-05 (bước Đọc song ngữ, bảng có ô điền, D-230), FR-GOAL-03, FR-LMS-01, 03, 04, FR-AI-04, FR-COM-01, 03, 07, FR-ADM-01. Phần chưa chốt: BQ-23, BQ-24, BQ-25. |
| v1.15 | 2026-12-17 | D-233..D-235 (chủ dự án cho phép): FR-ADM-04 tạo nhân sự, phân quyền nhân sự ở màn Tài khoản; FR-ADM-07 sửa thông tin và đặt lại mật khẩu tài khoản, gộp màn Nhân sự vào màn Tài khoản. |
| v1.16 | 2026-12-18 | D-243..D-244 (chủ dự án cho phép): FR-CLS-03 xếp nhiều học viên cùng khóa vào một lớp trong một lần, toàn bộ hoặc không, tối đa 50 người; khi chọn lớp hiện lịch tuần, giáo viên chính, ngày học và số chỗ còn trống. Chưa gửi email khi xếp lớp; không thu thập giờ rảnh của học viên. |
| v1.17 | 2026-12-18 | D-245 (chủ dự án cho phép): thêm FR-CLS-09 Danh sách người dạy cho giáo vụ: lớp đang phụ trách, số buổi tuần hiện tại, khung giờ dạy 4 tuần tới. |
| v1.18 | 2026-12-18 | D-246 (chủ dự án cho phép): công tắc "Cho xếp lại học viên đã học xong" trong cài đặt giáo vụ, mặc định tắt (FR-CLS-02, FR-CLS-03, FR-SES-03); xếp lớp từ chối tài khoản đã xóa. |
| v1.19 | 2026-12-22 | D-248 (chủ dự án cho phép): thêm dạng Clip phản xạ ba bước (FR-EX-04, FR-AI-03, FR-AI-04): viết trả lời dạng chat có Cam chấm, tập nói theo kịch bản, nói theo clip có chấm nền. Video phản xạ và Phản xạ nói giữ nguyên. Chi tiết: `docs/ba/reflex-clip-spec.md`. |
| v1.20 | 2026-12-24 | Rà soát theo hệ thống hiện tại (chủ dự án cho phép). Thêm FR-RET-04 Trang chủ học viên, FR-RET-05 Huy hiệu, FR-RET-06 Bảng xếp hạng, FR-ADM-08 Thư viện media, FR-SUP-04 Cài đặt hỗ trợ, NFR-SEC-08, NFR-USAB-03. Bổ sung hoặc sửa FR-AUTH-01, FR-TEST-01, FR-TEST-02, FR-EX-03, FR-EX-04, FR-EX-05, FR-EX-07, FR-AI-01, FR-AI-03, FR-AI-05, FR-COM-06, FR-RET-03, FR-ADM-04, FR-ADM-06, FR-EXAM-02, FR-EXAM-03, FR-ASG-02, FR-ASG-03, FR-ASG-04, FR-SES-03, FR-SUP-02, NFR-SEC-06 theo các quyết định dẫn trong từng mục. |

# **1\. GIỚI THIỆU (INTRODUCTION)**

## **1.1 Mục đích (Purpose)**

Tài liệu này đặc tả chi tiết toàn bộ các yêu cầu chức năng (Functional Requirements \- FR) và phi chức năng (Non-Functional Requirements \- NFR) cho sản phẩm ứng dụng bán lẻ khóa học tiếng Anh B2C độc lập. Tài liệu đóng vai trò là nguồn chân lý kỹ thuật (Single Source of Truth) phục vụ trực tiếp cho đội ngũ Kỹ thuật (Backend, Frontend, AI/ML), đội ngũ Kiểm thử (QA/QC), Thiết kế UI/UX và Ban Quản lý Dự án (PM/PO) trong suốt chu kỳ phát triển sản phẩm theo chuẩn IEEE 830 / ISO/IEC/IEEE 29148\.

## **1.2 Phạm vi sản phẩm (Product Scope)**

* **Tên sản phẩm:** PPS Smart English (B2C Retail Platform).  
* **Bối cảnh phân tách:** Hệ thống là một giải pháp B2C thương mại độc lập, tách rời hoàn toàn khỏi hệ thống LMS trường học liên kết hiện tại (`pps-education`), nhưng kế thừa tối đa nền tảng kiến trúc backend, công nghệ chấm AI và ngân hàng đề thi đã được chứng minh hiệu quả. pps-education tổ chức theo trường → lớp; hệ thống này tổ chức theo **khóa học → lớp**. Phần lớp học, giao bài, điểm danh chỉ tham khảo pps-education, không dùng lại mô hình trường.  
* **Hai loại khóa (D-117):** khóa tự học (SELF\_PACED) và khóa có lớp (CLASS\_BASED, sản phẩm chính). Hai loại dùng chung cây nội dung, bài tập, kiểm tra, AI chấm; khóa có lớp thêm lớp học, giáo viên, buổi học, điểm danh, bài được giao (Phân hệ 11). Chỉ phục vụ khóa online bán trên app/web (D-104).  
* **Lộ trình giai đoạn 1 (MVP):** Tập trung số hóa 3 nguyên tắc đầu tiên:  
  * Nguyên tắc 1: Học từ vựng qua phương pháp từ kết nối (Linking Words) và từ nối học thuật (Connectives).  
  * Nguyên tắc 2: 8 Yếu tố ngữ pháp.  
  * Nguyên tắc 3: Viết phát triển ý có AI dẫn dắt và chấm chữa.  
  * Kiến trúc dữ liệu được thiết kế mở rộng sẵn sàng tiếp nhận 21 nguyên tắc còn lại trong các giai đoạn sau.  
* **Sản phẩm bán:** khóa thuộc nhiều chương trình (IELTS, TOEIC…) do admin tạo qua giao diện quản trị (D-105); mỗi khóa bán theo các mức thời hạn do công ty quyết định, admin cấu hình (D-127); khóa có lớp có thêm lịch lớp (D-110). Không bán bản offline: khóa bán online, một số buổi của lớp có thể học offline (D-106, D-124). Không bán combo tự ghép; một gói bán khóa được mở kèm khóa khác (FR-COM-08). Không hoàn tiền. Chương trình làm trước: BQ-20. Danh mục 6 khóa IELTS và giá tham khảo: `docs/ba/decisions.md` mục 2.  
* **Nền tảng mục tiêu:** Web App Responsive (Desktop & Mobile Browser) làm trước; Mobile App Flutter (iOS & Android) làm sau web khóa tự học, song song với phần khóa có lớp trên web, dùng chung API (D-123). Màn quản trị, giáo viên, giáo vụ chỉ có trên web. Thời điểm đưa vào sử dụng do cấp trên quyết định.

## **1.3 Thuật ngữ & Từ viết tắt (Definitions & Acronyms)**

| Thuật ngữ / Viết tắt | Định nghĩa chi tiết |
| :---- | :---- |
| **B2C** | Business-to-Consumer: Mô hình thương mại hướng trực tiếp đến người học đại chúng. |
| **SRS** | Software Requirements Specification: Tài liệu đặc tả yêu cầu phần mềm tiêu chuẩn. |
| **Scaffolding** | Phương pháp sư phạm "giàn giáo", phỏng vấn dẫn dắt từng bước giúp người học tự xây dựng bài viết hoàn chỉnh. |
| **Từ nối (Connective Words)** | Các liên từ, cụm từ liên kết (Cause, Effect, Contrast, Addition) tạo mạch văn tự nhiên trong câu và bài viết. |
| **Từ kết nối (Linking Words)** | Phương pháp học từ vựng: ghép các từ có liên quan thành câu/đoạn văn trong video (dạng bài tập *Video từ kết nối*, ôn qua trắc nghiệm tự chấm). |
| **Freemium** | Mô hình cho phép trải nghiệm miễn phí giới hạn trước khi trả phí mua khóa. |
| **Lượt AI** | Đơn vị hạn mức dùng AI hiển thị cho học viên. Mỗi tác vụ AI trừ một số lượt theo trọng số. Token API chỉ ghi nội bộ để tính chi phí. |
| **Ví tuần** | Hạn mức lượt AI của một khóa đang còn hạn, nạp lại đủ mức mỗi 00:00 thứ Hai giờ Việt Nam, không cộng dồn. |
| **Pool lượt mua thêm** | Lượt AI học viên mua thêm, thuộc tài khoản, không reset theo tuần. |
| **Cam** | Trợ lý AI của sản phẩm: gợi ý khi luyện tập, trả lời câu hỏi học tập và câu hỏi hỗ trợ. |
| **Kiểm tra đầu vào** | Bài kiểm tra miễn phí xác định level (band) hiện tại của học viên. |
| **Q&A tư vấn** | Bộ câu hỏi xác định nhu cầu học (mục tiêu, thời gian, kỹ năng yếu); không dùng để xác định level. |
| **Ticket** | Yêu cầu hỗ trợ học viên gửi tới nhân viên, có trạng thái xử lý. |
| **VietQR** | Chuẩn thanh toán quét mã QR động chuyển khoản ngân hàng tự động đối soát tại Việt Nam. |
| **Chương trình (Program)** | Nhóm khóa cùng thang điểm và lộ trình, ví dụ IELTS, TOEIC. |
| **Khóa tự học** | Khóa không có lớp; học viên tự học bài giảng, bài tập, luyện tập, kiểm tra. |
| **Khóa có lớp** | Khóa có lớp học, giáo viên, buổi học, điểm danh, bài được giao. |
| **Lớp (Class)** | Nhóm học viên của một khóa có lớp, có ngày bắt đầu, ngày kết thúc, hình thức online/offline, sĩ số tối đa. |
| **Buổi học (Session)** | Một buổi nhóm hoặc kèm 1-1 của lớp; online có link Meet/Zoom, offline có giờ học. |
| **Bài được giao (Assignment)** | Bài lấy từ nội dung có sẵn của khóa, giáo viên giao cho lớp hoặc từng học viên, có hạn nộp. |
| **Unit, chương** | Cùng một cấp: Topic trong cây `Course → Level → Topic → Lesson` (D-124, tạm thời, chờ Phòng Đào tạo xác nhận). |
| **Học tuần tự** | Unit sau chỉ mở khi học viên xong unit trước (FR-LMS-04). |
| **Giáo vụ** | Quản lý đào tạo: tạo lớp, xếp lớp, phân công người dạy. |

## **1.4 Tài liệu tham khảo (References)**

* Sách & Phương pháp luận "24 Nguyên Tắc Vàng Khi Học Tiếng Anh" — Tác giả Nguyễn Hữu Phúc.  
* Tài liệu PRD v0.3 — Nền tảng Bán Khóa Học & Hệ Thống Bài Tập Thông Minh PPS.  
* Bộ tài liệu BA `docs/ba/` (quyết định, use case, user story, lộ trình).  
* Mã nguồn và Kiến trúc hệ thống `pps-education` (Spring Boot 3, Flyway, PostgreSQL, Cloudflare R2).

# **2\. MÔ TẢ TỔNG QUAN HỆ THỐNG (OVERALL DESCRIPTION)**

## **2.1 Bối cảnh & Kiến trúc tổng thể (Product Perspective)**

Hệ thống vận hành theo kiến trúc Client-Server hiện đại, phi tập trung (decoupled architecture):

* **Backend Core:** Dịch vụ RESTful API viết bằng Java 21 \+ Spring Boot 3, cơ sở dữ liệu PostgreSQL 17 quản lý phiên bản bằng Flyway, Redis cho Pub/Sub kết quả AI, rate limit và cache.  
* **Frontend Clients:** Web Client (React 19 \+ Vite \+ TailwindCSS) và Mobile Client (Flutter 3.x, dùng SQLite lưu tạm dữ liệu trên máy, D-125), cả hai kết nối độc lập với Backend Core qua giao thức HTTPS/REST và WSS/SSE.  
* **Soạn nội dung câu hỏi:** Văn bản giàu định dạng soạn bằng TipTap (React); máy chủ làm sạch HTML trước khi lưu. Ảnh trong câu hỏi tự đổi sang WebP và thu nhỏ khi tải lên.  
* **Hạ tầng Media:** Video bài giảng, ảnh và âm thanh của câu hỏi, file âm thanh học viên nộp được lưu trên MinIO riêng của dự án (truy cập qua S3 API), kết hợp YouTube Private Embed.  
* **AI Engine:** Tích hợp LLM API (Anthropic) và Whisper STT thông qua hàng đợi bất đồng bộ (Asynchronous Queue Worker) để xử lý chấm điểm và hội thoại; chấm nói theo engine GOPT \+ wav2vec2 \+ Whisper như `pps-education`. Mọi nhà cung cấp gọi qua interface `AiGradingProvider`.  
* **Cổng thanh toán:** Kết nối qua interface `PaymentGateway`. Cổng thật chưa chốt (chờ Kế toán); trong lúc chờ dùng cổng giả lập và link kích hoạt.

## **2.2 Các tác nhân hệ thống (User Classes & Actors)**

* **Khách vãng lai (Guest):** Người dùng chưa đăng nhập; được duyệt danh mục khóa học, xem bài giảng mẫu, làm bài tập thử, làm Q&A tư vấn.  
* **Học viên Phổ thông (Free/Trial Student):** Đã đăng ký tài khoản; được làm kiểm tra đầu vào miễn phí và học thử Topic đầu của mỗi khóa (chi tiết học thử: BQ-10). Không được cấp lượt AI; lượt AI chỉ có khi mua khóa hoặc mua gói lượt.  
* **Học viên Trả phí (Paid/Premium Student):** Đã mua khóa học còn hạn; được mở khóa toàn bộ bài giảng, bài tập, bài thi của khóa và ví tuần lượt AI của khóa.  
* **Nhân sự nội bộ:** Mỗi người có một hoặc nhiều role; quyền thực tế theo bảng quyền (FR-ADM-04). Role mặc định gồm ít nhất: Admin, Giám đốc, Kế toán, Nhân viên hỗ trợ, Biên tập viên (Phòng Đào tạo), Giáo viên, Trợ giảng, Quản lý đào tạo (Phân hệ 11). Giáo viên, trợ giảng có thể là cộng tác viên (D-111).  
* **Giáo viên:** trong lớp được phân công: xem tiến độ, giao bài, tạo và đổi buổi học, điểm danh, sửa điểm và nhận xét, mở sớm unit (D-99, D-124).  
* **Trợ giảng:** cùng quyền thao tác như giáo viên trong lớp được phân công; kiêm gia sư kèm 1-1 (D-99, D-108).  
* **Quản lý đào tạo (giáo vụ):** tạo lớp, xếp và chuyển lớp, phân công giáo viên, trợ giảng, xếp lịch kèm 1-1, xem báo cáo mọi lớp (D-109); cấp tài khoản và xếp lớp cho học viên trường liên kết (FR-CLS-08, D-206).  
* **Học viên trường liên kết:** do giáo vụ cấp tài khoản, khóa học và lớp (D-206); lần đầu đăng nhập phải đặt mật khẩu mới và chấp thuận điều khoản mới vào học được (FR-AUTH-04).  
* **Học viên dưới 18 tuổi:** đăng ký cần phụ huynh chấp thuận điều khoản; không có tài khoản phụ huynh (D-114).  
* **Cam — trợ lý AI:** Tác nhân hệ thống gợi ý khi luyện tập, trả lời câu hỏi học tập và hỗ trợ.  
* **Hệ thống AI bên ngoài (External AI Services):** LLM Provider (chấm Writing, hội thoại Scaffolding, Cam), Whisper Provider và engine chấm nói.  
* **Hệ thống Cổng thanh toán (Payment Gateway):** Tiếp nhận thông tin đơn hàng và gửi webhook xác thực giao dịch thành công.

## **2.3 Môi trường vận hành (Operating Environment)**

* **Web Client:** Chạy trên các trình duyệt hiện đại (Chrome 110+, Safari 16+, Edge 110+, Firefox 110+) trên Desktop, Tablet và Mobile.  
* **Mobile Client:** Hỗ trợ hệ điều hành iOS 15.0+ và Android 10.0+ (API Level 29+).  
* **Hạ tầng Server:** Server riêng của công ty, Container Linux (Docker Compose), Cloudflare Tunnel \+ nginx, RAM tối thiểu 8GB, CPU 4 Cores.

# **3\. YÊU CẦU GIAO DIỆN BÊN NGOÀI (EXTERNAL INTERFACE REQUIREMENTS)**

## **3.1 Giao diện người dùng (User Interface \- UI/UX)**

* **Thiết kế nguồn:** Giao diện theo file Figma của dự án. Màu, bo góc, đổ bóng lấy từ token Figma (cấu hình trong `Web/tailwind.config.js`); phông Nunito (có tiếng Việt). Dữ liệu hiển thị trong Figma (tên khóa, đề, đáp án) là dữ liệu mẫu.  
* **Quy chuẩn bố cục:** Responsive mobile-first, vùng chạm tối thiểu 48x48px trên thiết bị di động.

## **3.2 Giao diện phần mềm & Giao thức (Software & Protocol Interfaces)**

* **Giao diện CSDL:** PostgreSQL JDBC Driver qua HikariCP connection pool.  
* **Giao diện Lưu trữ:** AWS S3 SDK tương thích MinIO Object Storage.  
* **Giao thức mạng:** 100% kết nối qua HTTPS/TLS 1.3; Server-Sent Events (SSE) cho phản hồi thời gian thực từ AI.

# **4\. ĐẶC TẢ YÊU CẦU CHỨC NĂNG (FUNCTIONAL REQUIREMENTS)**

## **PHÂN HỆ 1: XÁC THỰC & HỒ SƠ HỌC VIÊN (MODULE 1: AUTHENTICATION & PROFILES)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-AUTH-01** | Đăng ký tài khoản | MVP hỗ trợ đăng ký qua Google OAuth2 hoặc **tên đăng nhập** kèm mật khẩu (tối thiểu 8 ký tự, không bắt buộc chữ hoa, số hay ký tự đặc biệt). Tên đăng nhập bắt buộc, duy nhất, 3–30 ký tự gồm chữ a–z không dấu, số, dấu chấm, gạch dưới, bắt đầu bằng chữ hoặc số, không phân biệt hoa thường (lưu chữ thường). Email không bắt buộc; nếu có thì duy nhất, được gửi email xác thực và dùng để lấy lại mật khẩu. Tài khoản Google mới được hệ thống đặt tên đăng nhập từ email. Lỗi: tên đăng nhập sai quy tắc hoặc đã có người dùng, email đã có người dùng thì báo tại ô (D-208). Apple Sign-in bắt buộc trước khi phát hành lên App Store (NFR-MOB-01). Đăng ký bằng số điện thoại chưa làm trong MVP. Tài khoản mới không được cấp lượt AI. Đăng ký **bắt buộc ngày sinh**: dưới 18 tuổi phải có phụ huynh chấp thuận bộ điều khoản dành cho người dưới 18 trước khi tạo tài khoản; từ 18 tuổi chấp thuận bộ điều khoản thường (D-114). Người dưới 18 tuổi tick một ô xác nhận phụ huynh đã đồng ý; không thu thông tin phụ huynh, không OTP; hệ thống lưu thời điểm và phiên bản điều khoản (D-129). Nội dung hai bộ điều khoản: chờ pháp chế (BQ-17). Lỗi: thiếu ngày sinh hoặc chưa chấp thuận thì không tạo tài khoản; ngày sinh ở tương lai hoặc không hợp lệ thì báo lỗi tại ô nhập. Đăng ký Google phải bổ sung ngày sinh và chấp thuận trước khi vào học. |
| **FR-AUTH-02** | Đăng nhập & Quản lý phiên | Cấp phát JWT Token (Access Token hiệu lực 15 phút, Refresh Token hiệu lực 30 ngày lưu trong HttpOnly Cookie; app mobile gửi header `X-Client: mobile` để nhận và gửi Refresh Token trong body, lưu bằng secure storage, D-94). Hỗ trợ đăng xuất và hủy token từ xa. Đăng nhập bằng tên đăng nhập hoặc email (có `@` là email) kèm mật khẩu, không phân biệt hoa thường; giới hạn thử sai theo tên đăng nhập hoặc email kèm IP và theo từng tài khoản (D-208). Quên mật khẩu nhận tên đăng nhập hoặc email, chỉ gửi link khi tài khoản có email, luôn trả thông báo chung; tài khoản không có email nhờ giáo vụ cấp lại mật khẩu tạm (FR-CLS-08). |
| **FR-AUTH-04** | Thiết lập tài khoản lần đầu | Tài khoản do giáo vụ cấp (FR-CLS-08) ở trạng thái chờ thiết lập: chưa học được cho đến khi chính học viên hoàn tất một màn gồm mật khẩu mới (tối thiểu 8 ký tự, khác mật khẩu tạm), ngày sinh (điền sẵn từ danh sách nhập, sửa được) và chấp thuận điều khoản theo FR-AUTH-01 (dưới 18 tuổi: phụ huynh tick chấp thuận; từ 18 tuổi: điều khoản thường). Vào màn này bằng mật khẩu tạm (đăng nhập bằng tên đăng nhập, xong chuyển thẳng tới màn) hoặc bằng link mời qua email (dùng một lần, hiệu lực 7 ngày, xong thì đăng nhập luôn; chỉ với tài khoản có email, D-208). Trong lúc chờ, API khu Học viên trả 403 `account_setup_required`. Mật khẩu tạm hết hạn sau 14 ngày nếu chưa dùng để thiết lập; hết hạn thì đăng nhập báo liên hệ giáo vụ để cấp lại. Lỗi: mật khẩu mới trùng mật khẩu tạm, ngày sinh không hợp lệ, thiếu chấp thuận thì báo tại ô và không lưu gì (D-206). |
| **FR-AUTH-03** | Quản lý Hồ sơ & Streak | Cho phép cập nhật thông tin cá nhân, theo dõi chuỗi ngày học liên tục (Streak), số XP tích lũy và điều chỉnh mục tiêu đầu ra linh hoạt theo từng khóa học. |
| **FR-AUTH-05** | Học viên tự xóa tài khoản | Học viên (tài khoản chỉ có vai trò học viên) tự xóa tài khoản ở màn Bảo mật. Xác nhận bằng gõ lại tên đăng nhập hoặc email của tài khoản (không phân biệt hoa thường) và mật khẩu hiện tại; tài khoản chỉ đăng nhập Google chỉ cần gõ tên đăng nhập hoặc email (D-208). Xóa ngay, không có thời gian chờ, học viên không tự khôi phục. Đây là soft delete: hồ sơ, lượt làm, đơn hàng, quyền học và lịch sử được giữ; tài khoản chuyển trạng thái `DELETED`, lưu thời điểm xóa, email gốc và tên đăng nhập gốc; email và tên đăng nhập được giải phóng để đăng ký tài khoản mới (không có tiến độ cũ); liên kết Google bị tách nên đăng nhập Google lần sau tạo tài khoản mới. Khi xóa: thu hồi mọi phiên (FR-AUTH-02), vô hiệu link email chưa dùng, xóa thiết bị nhận thông báo, rút khỏi các lớp đang học (ghi nhật ký rút lớp); ghi nhật ký `SELF_DELETE` (FR-ADM-05). Sau khi xóa, Access Token còn hạn bị từ chối (401 `account_deleted`); đăng nhập, làm mới phiên, đăng nhập Google, quên mật khẩu và link mời đều không dùng được tài khoản đã xóa. Lỗi: email không khớp hoặc sai mật khẩu thì báo tại ô và không đổi gì; sai quá 5 lần trong 15 phút thì báo chờ; tài khoản nhân sự thì từ chối (409 `staff_account`) (D-207). |

## **PHÂN HỆ 2: KHẢO SÁT MỤC TIÊU, KIỂM TRA ĐẦU VÀO & ĐIỀU HƯỚNG KHÓA HỌC (MODULE 2: GOAL, PLACEMENT & CATALOG NAVIGATION)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-GOAL-01** | Q&A tư vấn nhu cầu | Khách và học viên trả lời bộ câu hỏi tư vấn (bộ tạm, Phòng Đào tạo sửa được trong CMS) để xác định mục tiêu, band mong muốn, thời gian học mỗi tuần và kỹ năng muốn cải thiện. Q&A không dùng để xác định level. Khách chưa đăng nhập: câu trả lời lưu ở trình duyệt và ghi vào hồ sơ khi đăng ký. Làm lại thì ghi đè kết quả cũ. Khi chưa có kết quả kiểm tra đầu vào, học viên có thể tự chọn trình độ ước lượng. |
| **FR-GOAL-02** | Hệ quy chiếu mục tiêu động | Lưu trữ mục tiêu theo cặp `(chương trình, giá trị)`; giá trị theo thang điểm của chương trình, không cố định band IELTS (D-105). |
| **FR-GOAL-03** | Đề xuất khóa học | Gợi ý khóa trong cùng chương trình, dựa trên level (FR-TEST-02) và nhu cầu (FR-GOAL-01), theo thang điểm của chương trình đó (D-105): chọn khóa có đầu vào ≤ điểm hiện tại < đầu ra; nếu band mục tiêu cao hơn đầu ra thì gợi ý thêm các khóa kế tiếp theo thứ tự. Chưa có kết quả kiểm tra đầu vào thì gợi ý theo trình độ tự chọn kèm lời mời làm kiểm tra. Bảng ánh xạ band → khóa lấy từ dải đầu vào/đầu ra của khóa, Phòng Đào tạo sửa được. **Gợi ý theo kỹ năng yếu:** kỹ năng có band thấp hơn band tổng từ một mức cấu hình được thì gợi ý thêm khóa luyện kỹ năng đó có dải band chứa band của kỹ năng; không có thì gợi ý khóa toàn diện có dải band đó. Kỹ năng không có trong kiểm tra đầu vào (Viết, Nói) thì dựa vào "kỹ năng muốn cải thiện" của FR-GOAL-01 và band tổng. Mỗi gợi ý nêu lý do. Không còn khóa phù hợp thì chỉ hiện gợi ý theo band tổng. |
| **FR-TEST-01** | Kiểm tra đầu vào | Có hai dạng đề: IELTS và CEFR; mỗi dạng có nhiều đề cùng xuất bản. Người làm chọn dạng, rồi chọn đề (D-254). Kết quả theo thang điểm của dạng đề (FR-TEST-02). Học viên làm miễn phí bài kiểm tra đầu vào do Phòng Đào tạo soạn (FR-ADM-06), giao diện mô phỏng thi, đếm ngược theo giờ máy chủ, không được tạm dừng; hết giờ thì máy chủ tự nộp. Mất mạng: câu trả lời lưu tạm trên máy và gửi lại khi có mạng. Phần Writing/Speaking (nếu có) chấm AI, không trừ lượt, giới hạn tần suất. Đề gồm Nghe, Đọc, Ngữ pháp, chưa có Writing/Speaking trong MVP (D-39); phần Nghe được nghe tự do, không có script (D-253). Số lần làm lại là một con số cấu hình chung, đếm theo từng đề; để trống là không cho làm lại (D-23, D-254). Khách chưa đăng nhập làm được, phải đăng ký hoặc đăng nhập mới xem kết quả (D-39). Nội dung đề: chờ Phòng Đào tạo. |
| **FR-TEST-02** | Kết quả kiểm tra đầu vào | Hiển thị band ước tính từng kỹ năng và level tổng; lưu vào hồ sơ để dùng cho FR-GOAL-03. Phần chấm AI bị lỗi: hiển thị "đang chấm", chấm lại tự động, level tạm tính từ phần đã chấm. Đề IELTS hiện band từng kỹ năng, band tổng và khóa gợi ý. Đề CEFR quy % từng kỹ năng ra trình độ theo bảng riêng của đề (Dưới A1, A1, A2, B1, B2, C1, C2), trình độ chung là trung bình làm tròn gần nhất, lẻ một nửa thì lên; khóa gợi ý gán theo trình độ. Trình độ chốt lúc nộp. Đề CEFR chưa có bảng thì chỉ hiện số câu đúng và %. Bài CEFR không thay band IELTS đã có (D-254, D-255). Không hiện đáp án từng câu (D-90). Mốc % và khóa của từng trình độ: chờ Phòng Đào tạo nhập. |

## **PHÂN HỆ 3: QUẢN LÝ & TRÌNH PHÁT BÀI GIẢNG VIDEO (MODULE 3: COURSE & VIDEO LMS)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-LMS-01** | Cấu trúc phân cấp nội dung | Tổ chức khóa học theo mô hình cây: `Course` \-\> `Level` \-\> `Topic` \-\> **phần học** (FR-LMS-06) \-\> các mục: `Lesson`, thẻ từ, bộ bài tập (bài giảng phân loại theo mục đích: Lý thuyết `THEORY`, Từ vựng `VOCABULARY`, Ngữ pháp `GRAMMAR`, Kỹ năng `SKILLS`, Chữa bài `REVIEW`). Khóa thuộc một **chương trình** và một **loại** (tự học / có lớp); admin tạo khóa qua giao diện quản trị. Mỗi khóa có cài đặt học tuần tự bật/tắt và % thời lượng xem để tính xong bài giảng (mặc định 80%) (D-117, D-122, D-124, D-185). Mỗi khóa thuộc một danh mục (ví dụ Toàn diện, Theo kỹ năng, Bổ trợ) do admin quản lý, độc lập với chương trình và loại khóa; trang Khóa học lọc được theo danh mục (D-228). |
| **FR-LMS-02** | Trình phát Video tương tác | Streaming video bài giảng độ trễ thấp từ MinIO / YouTube Private; phụ đề tương tác song ngữ chạy đồng bộ. Chạm vào từ vựng/cụm từ có trong giải nghĩa của phụ đề sẽ dừng video và mở popup giải nghĩa \+ phát âm; đóng popup thì video phát tiếp. |
| **FR-LMS-03** | Theo dõi tiến độ xem video | Tự động ghi nhận thời lượng xem; đánh dấu bài học hoàn thành khi học viên theo dõi đạt từ % thời lượng admin cài cho khóa trở lên (mặc định 80%). Quy tắc % thời lượng chỉ áp dụng cho bài giảng có video. Bài học theo bước: BQ-23. Thẻ từ: BQ-24. |
| **FR-LMS-04** | Học tuần tự | Khi khóa bật học tuần tự: bài giảng và bài tập của unit sau chỉ mở khi học viên **xong unit trước** = mọi bài giảng của unit đạt hoàn thành (FR-LMS-03) và đã nộp mọi bài tập sẵn của unit, không cần điểm tối thiểu; unit không có loại mục nào thì không xét loại đó. Thẻ từ có tính hay không: BQ-24. Học tuần tự chỉ khóa giữa các unit, không khóa giữa các phần học trong một unit. Kiểm tra chương (cuối mỗi unit) phải nộp mới mở unit sau, không cần đạt (D-119, D-122, D-124). Giáo viên, trợ giảng được mở sớm unit cho cả lớp hoặc từng học viên (FR-CLS-06). Bài được giao nằm ở unit chưa mở thì mở riêng bài đó cho người được giao (FR-ASG-01). Lỗi: học viên mở trực tiếp nội dung chưa mở (qua link) thì máy chủ từ chối, không trả video hay câu hỏi; giao diện hiện unit đang khóa và việc còn thiếu. Khi tắt học tuần tự: mở hết. |
| **FR-LMS-05** | Bài học theo bước | Bài giảng (`Lesson`) có thể là một chuỗi **bước** thay cho video. **Loại bước:** (1) Tình huống: hội thoại có nghe từng câu, chạm từ xem nghĩa, 1 câu hỏi hiểu ý; (2) Săn mẫu: chạm tìm từ trong đoạn văn; (3) Xếp nhóm: phân từ vào 2 nhóm để tự rút ra quy tắc; (4) Quy tắc: đổi chủ ngữ xem câu đổi theo, lật thẻ ví dụ; (5) Sửa lỗi: chạm từ sai rồi sửa; (6) Luyện nhanh: trộn nhiều kiểu câu; (7) Dùng thật: điền câu về người, việc có thật, ghép thành đoạn văn; (8) Ghi nhớ: thẻ tóm tắt; (9) Đọc song ngữ: đoạn văn tiếng Anh chia từng đoạn, nghe được từng đoạn, chạm để xem bản tiếng Việt. Bước Quy tắc chèn được **bảng** (ví dụ bảng công thức, bảng mẫu câu); ô trong bảng có thể để trống cho học viên điền và được chấm ngay như câu hỏi trong bước. Một bài không bắt buộc đủ các loại; người soạn chọn, sắp thứ tự, dùng lặp được. **Luồng học:** màn giới thiệu (mục tiêu, số bước, số phút), làm lần lượt từng bước có thanh tiến độ, màn kết quả liệt kê từng câu. **Câu hỏi trong bước:** trả lời sai lần 1 thì Cam gợi ý và cho làm lại; sai lần 2 thì hiện đáp án kèm giải thích, câu đó quay lại một lần ở cuối bước (trừ câu hỏi của bước Tình huống). Gợi ý, báo sai, giải thích chỉ hiện trong bong bóng Cam (D-150, D-163). Học viên được bỏ qua câu hoặc bước. **Luồng soạn (CMS):** danh sách bước (thêm, đổi thứ tự, nhân bản, xóa), ô nhập theo loại bước, khung xem trước bấm thử được; bước thiếu nội dung bắt buộc được đánh dấu và chặn xuất bản. **Lỗi:** mất mạng hoặc thoát giữa chừng thì không mất phần đã làm; câu cần nghe mà không phát được âm thanh thì cho bỏ qua. Chưa chốt: điều kiện hoàn thành, quyền soạn, nguồn câu hỏi, nguồn âm thanh, giai đoạn (BQ-23); phần chạm các mục này chưa code. |
| **FR-LMS-06** | Phần học linh hoạt | **Tác nhân:** học viên; người soạn nội dung có quyền. Topic gồm các phần học có thứ tự. Mỗi phần có tên do người soạn đặt (ví dụ "Từ vựng", "Lesson 1"), kỹ năng không bắt buộc (Từ vựng, Ngữ pháp, Nghe, Đọc, Viết, Nói; để trống khi phần gồm nhiều kỹ năng) và các mục có thứ tự chung: video, bài học theo bước (FR-LMS-05), thẻ từ (FR-LMS-07), bộ bài tập. Không loại nào bắt buộc; một kỹ năng dùng được nhiều phần; một unit trộn được phần theo kỹ năng và phần theo sách. **Luồng học:** lộ trình hiện phần học rồi tới các mục đúng thứ tự người soạn đặt; xong một mục thì có nút sang mục kế tiếp, kể cả khi mục kế tiếp là bài tập. **Luồng soạn:** thêm, đổi tên, sắp thứ tự, nhân bản, xóa phần; thêm mục, sắp thứ tự, chuyển mục sang phần khác; có mẫu dựng sẵn để tạo nhanh (Toàn diện, Theo sách, Luyện một kỹ năng), mẫu chỉ là gợi ý, sửa được hết. **Nội dung cũ:** unit chưa chia phần hiện như trước, không mất tiến độ. **Lỗi:** phần chưa có mục nào đã xuất bản thì học viên không thấy; xóa phần còn mục thì phải chuyển mục đi trước; hai người cùng sắp thứ tự thì người lưu sau được báo tải lại. |
| **FR-LMS-07** | Thẻ từ | Bộ thẻ từ là một mục của phần học. Mặt trước: từ, từ loại, phiên âm, nút nghe; mặt sau: nghĩa, ví dụ. Thẻ phải có nghĩa mới xuất bản được. Học viên lật thẻ, chọn "Chưa nhớ" hoặc "Nhớ rồi"; thẻ chưa nhớ quay lại cuối lượt. Không chấm điểm, không trừ lượt. **Lỗi:** không có âm thanh thì ẩn nút nghe; thoát giữa chừng thì giữ phần đã học. Lịch ôn lặp lại ngắt quãng và sổ từ cá nhân chưa thuộc yêu cầu này. Nguồn từ, điều kiện hoàn thành: BQ-24. |

## **PHÂN HỆ 4: NGÂN HÀNG CÂU HỎI & ĐỘNG CƠ BÀI TẬP TƯƠNG TÁC (MODULE 4: MULTI-TYPE EXERCISE ENGINE)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-EX-01** | Bài tập Từ nối & Video từ kết nối | *Từ nối (Connectives):* Trắc nghiệm logic ngữ cảnh (Cause, Effect, Contrast, Addition); Ghép nối 2 vế câu bằng liên từ; Điền từ nối vào chỗ trống trong đoạn văn ngữ cảnh. *Video từ kết nối (Linking Words):* Bài tập luyện từ vựng gồm video đọc đoạn văn chứa các từ kết nối ghép thành câu và trắc nghiệm tự chấm về các từ trong video (D-159, D-185). |
| **FR-EX-02** | Bài tập 8 Yếu tố ngữ pháp | 8 yếu tố là các cấu trúc áp dụng vào bài viết IELTS: Mệnh đề quan hệ tính ngữ; Câu đảo ngữ; Câu bị động; Chủ ngữ giả; Mệnh đề phân từ; Mệnh đề danh từ; Sử dụng "seem, be likely, tend to"; Các cấu trúc quen thuộc khác. Bài tập bao gồm: Nhận diện cấu trúc trong câu mẫu; Tìm và sửa lỗi sai (Spot & Fix); Xếp khối tạo câu đúng cấu trúc; Viết lại câu bằng cấu trúc yêu cầu. |
| **FR-EX-03** | Chấm điểm & Giải thích tức thì | Tự động chấm điểm bài tập cấu trúc tức thì (\< 100ms) kèm lời giải thích ngữ pháp chi tiết cho các phương án đúng và sai. Mỗi bộ bài thường có ngưỡng Đạt/Chưa đạt theo %, mặc định 70, sửa được trong CMS; bằng ngưỡng là đạt. Câu Viết/Nói tính vào điểm bộ; còn câu đang chấm thì chưa chốt Đạt/Chưa đạt. Luyện ép theo quy tắc riêng (FR-EX-10); kiểm tra đầu vào không áp dụng (D-145). |
| **FR-EX-04** | Dạng bài Luyện tập PPS | Hỗ trợ 39 dạng bài "Luyện tập PPS" theo Figma (danh sách và cách chấm: `docs/ba/use-cases.md` mục 3.1), phần lớn kế thừa `pps-education`. Dữ liệu lưu theo kiểu chấm; giao diện theo dạng hiển thị. Dạng tự chấm trả kết quả ngay (FR-EX-03); dạng viết/nói chấm AI qua hàng đợi và trừ lượt (FR-AI-04). Một số dạng cho phép thử lại kèm gợi ý khi sai lần đầu. Ngoài 39 dạng có thêm **Clip phản xạ** (D-248): một video chia câu hỏi theo mốc, học viên đi qua ba bước theo thứ tự cho cả clip: (1) viết trả lời từng câu dạng chat, Cam chấm cả vòng, hỏi lại câu chưa đạt; (2) đọc to câu trả lời của mình để tập, chỉ kiểm có nói; (3) xem clip, video dừng ở mốc người soạn đặt, học viên tự bấm ghi âm và trả lời. Chỉ dùng ở bài tập luyện tập, đề luyện tập và bài giao, không dùng ở đề thi và kiểm tra đầu vào. Thêm dạng **Đọc to từ** (D-240): học viên đọc từ vào micro, hệ thống chấm phát âm theo FR-AI-05; điểm từ 80 trở lên là đúng (chỉnh được). Chỉ dùng ở bộ luyện tập, không dùng ở đề thi và kiểm tra đầu vào. |
| **FR-EX-05** | Dạng bài IELTS 4 kỹ năng | Reading, Listening, Writing (Task 1, Task 2), Speaking (Part 1–3) với giao diện giống thi trên máy: đề bên trái, câu hỏi bên phải, thanh điều hướng câu, đánh dấu câu xem lại. Mỗi bài thuộc một trong 2 chế độ: Luyện tập (được tạm dừng, có Cam gợi ý, FR-AI-06) hoặc Mô phỏng thi (FR-EXAM-01). Người soạn đặt chế độ cho bộ bài, giáo viên đặt được chế độ khi giao bài; học viên không chọn, bấm vào bài là làm ngay (D-155). Kết quả Reading/Listening gồm số câu đúng, band (FR-EXAM-03) và giải thích từng câu. |
| **FR-EX-06** | Thời gian làm bài, tạm dừng | Thời gian làm bài cấu hình theo từng đề / bộ bài tập. Chế độ Luyện tập: được tạm dừng, lưu câu trả lời và thời gian còn lại, mở lại thì làm tiếp. Chế độ Kiểm tra / Thi: không tạm dừng. Hết giờ thì máy chủ tự nộp. |
| **FR-EX-07** | Luyện thêm | Gồm hai phần, không tính vào tiến độ Topic/Unit, có XP. **(1) Luyện thêm theo Topic** (D-152), lọc theo Level và dạng bài: *Ôn lại* Topic đã hoàn thành (theo dạng mặc định 10 câu) và *Thử thách* Topic mới hơn mà học viên có quyền học (mặc định 12 câu); số câu không quá 15% số câu hợp lệ, ưu tiên câu từng sai. Các con số chỉnh được. Nguồn câu là bộ luyện tập đã xuất bản của khóa còn hạn; không lấy từ đề thi, kiểm tra đầu vào, Luyện ép. **(2) Đề luyện tập theo kỹ năng** (D-187, D-188): đề soạn riêng, mỗi đề một kỹ năng (Ngữ pháp, Từ vựng, Nghe, Đọc, Viết, Nói), gắn nhiều khóa và chủ đề, có chế độ Luyện tập hoặc Thi thử, có cờ cho học thử (đề Thi thử không học thử). Học viên thấy đề khi có khóa được gắn hoặc đề cho học thử. **Trừ lượt AI:** câu tự chấm không trừ; Viết/Nói trừ ví tuần của khóa chứa câu, với đề luyện tập là khóa ghi trên lượt làm, hết ví thì trừ pool mua thêm (FR-AI-04). Danh sách kỹ năng chính thức và mục luyện lại câu sai: BQ-14. |
| **FR-EX-08** | Kết quả cuối bài | Lưu đáp án, đúng/sai, điểm từng phần, số lần làm và thời gian từng câu. Cuối bài hiện số câu đúng, các câu sai nhiều (theo số lần sai tích lũy của học viên) và phần yếu theo kỹ năng, dạng bài, yếu tố ngữ pháp. Bài ở chế độ Luyện ép chỉ hiện số câu đúng, theo từng part ngay khi nộp part (FR-EX-10). |
| **FR-EX-09** | Hồ sơ năng lực học viên | Tổng hợp từ FR-EX-08 theo từng học viên: điểm mạnh, điểm yếu theo kỹ năng (Listening, Reading, Writing, Speaking) và theo dạng bài hoặc chủ điểm, diễn biến theo thời gian, gợi ý cần cải thiện. Học viên xem của mình; giáo viên xem học viên trong lớp mình phụ trách (NFR-SEC-05). |
| **FR-EX-10** | Luyện ép | Phương pháp luyện tập cho bài Listening và Reading, làm đi làm lại đến khi đạt, theo kiểu thi, không phải bài kiểm tra. Người tạo đề bật cho bộ bài; người tạo đề hoặc giáo viên (khi giao bài) cấu hình: số lần nghe mỗi part trong một lượt (chỉ bài Nghe, mặc định 3; số đặt riêng cho một part thì ưu tiên), ngưỡng đạt tính theo % số câu đúng (mặc định 70%, đặt cho cả bài hoặc từng part), N lượt để hiện câu sai nhiều (chỉ bài Nghe, mặc định 3), số lần sai để một câu là sai nhiều (mặc định 3). **Luồng:** bài có từ hai part trở lên thì nộp và chấm từng part; nộp xong, popup hiện số câu đúng trên tổng số câu của part và đạt hay chưa, kèm hai nút "Làm lại phần này" và "Phần tiếp theo" (part chưa đạt để làm lại sau được). Xong mọi part thì hiện màn tổng kết, học viên nhấn thẳng vào một part để làm lại part đó (kể cả part đã đạt) hoặc làm lại cả bài; không giới hạn số lần, kết quả đạt không bị mất dù lượt sau thấp hơn. Bài một part, bài có câu không thuộc part nào và bài thi thì nộp một lần. Không bao giờ cho biết câu nào đúng hay sai sau một lượt và không hiện đáp án. **Xét đạt:** ngưỡng theo part thì mỗi part có ngưỡng đạt ở một lượt bất kỳ, đủ hết thì cả bài đạt; ngưỡng cả bài thì khi đã nộp đủ mọi part, tổng số câu đúng theo lượt mới nhất của từng part đạt ngưỡng. **Đã nộp:** bài giao và học tuần tự chỉ tính là đã nộp khi mọi part đã nộp ít nhất một lần; thời điểm nộp là lúc nộp part cuối cùng còn thiếu. **Bài Nghe:** không tua; chỉ nghe lại sau khi audio phát hết, tính trong số lần nghe; cứ sau N lượt của một part (đếm riêng từng part) thì hiện danh sách câu sai nhiều của part đó (3 câu sai nhiều nhất, có nút xem toàn bộ), học viên chọn câu để xem script. **Bài Đọc:** không có danh sách câu sai nhiều; khi làm lại part có câu đã sai từ số lần đã đặt, Cam hiện gợi ý soạn sẵn của các câu đó trong bong bóng, máy chủ không gửi mã hay số thứ tự câu. Không có ngưỡng mở unit kế và không chặn học tuần tự. Chế độ Thi: audio tự phát, học viên không thao tác, số lần nghe do người tạo đề đặt. Các chế độ luyện tập khác nghe và tua tự do. |

## **PHÂN HỆ 5: TRỢ LÝ AI VIẾT PHÁT TRIỂN Ý & CHẤM CHỮA BÀI (MODULE 5: AI WRITING & EVALUATION ENGINE)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-AI-01** | Dẫn dắt phát triển ý (Scaffolding) | Bước 1: Hiển thị câu hỏi dẫn dắt (Root Question). Bước 2: AI hỏi sâu 2–3 câu hỏi tiếp nối dựa trên câu trả lời của học viên. Bước 3: AI tự động tổng hợp câu trả lời thành bản nháp hoàn chỉnh có từ kết nối. Học viên xem lại được các bài viết trước: câu hỏi, câu trả lời, bản nháp và kết quả chấm; vào lại một câu thì viết tiếp bài dở hoặc xem kết quả gần nhất (D-84). |
| **FR-AI-02** | Chấm bài tự luận AI chuyên sâu | Kế thừa rubric PPS: Bôi đỏ lỗi sai trên bài gốc (`markedAnswer`), đưa ra bản sửa chuẩn (`correctedAnswer`) bảo toàn ý tưởng gốc, phân tích tần suất/độ chính xác của từ kết nối, đánh giá các yếu tố trong 8 Yếu tố ngữ pháp đã dùng đúng hoặc sai kèm gợi ý nâng cấp câu, cảnh báo lạc đề (`gateNote`). |
| **FR-AI-03** | Chấm phát âm & Phản xạ nói | Thu âm câu trả lời qua mic; sử dụng Whisper STT chuyển thành văn bản; chấm điểm độ chính xác phát âm, độ trôi chảy và thời gian phản xạ theo rubric. Tải âm thanh lên bằng presigned POST policy: backend xin quyền tải lên (kiểm tra người dùng, lượt làm bài, giới hạn tần suất và quota), khóa file do server sinh, giới hạn dung lượng và kiểu audio, hết hạn ngắn. Client tải thẳng lên MinIO, rồi gọi xác nhận để backend kiểm tra dung lượng và kiểu file thật trước khi tạo job chấm. File không được xác nhận trong thời hạn sẽ bị xóa tự động. Clip phản xạ (D-248): bước nói theo clip chấm phát âm, trôi chảy từng bản ghi ngay khi nộp, chạy nền; hết clip, Cam chấm nội dung cả clip một lần; bước tập nói không tải âm thanh lên, chỉ kiểm học viên có nói trên thiết bị. **Luyện phản xạ nói** (D-183, D-197, D-198): bộ 5–10 câu hỏi ngắn; máy phát câu hỏi, phát xong thì tự ghi âm; giới hạn trả lời mặc định 30 giây, người soạn chỉnh trong 15–30 giây. Học viên nghe lại được câu hỏi (đồng hồ tính lại), bỏ qua được câu; thoát giữa chừng thì làm tiếp. Mỗi câu chấm nền phát âm và trôi chảy, không trừ lượt; nộp đủ bộ thì Cam chấm đúng ý cả bộ một lần và trừ 1 lượt (trọng số chỉnh được). Thời gian phản xạ (nhanh dưới 2 giây, bình thường 2–4 giây, chậm trên 4 giây, ngưỡng chỉnh được) chỉ để tham khảo, không vào band. |
| **FR-AI-04** | Lượt AI theo tuần, theo khóa | Mỗi khóa mua riêng hoặc được cấp riêng còn hạn có một ví tuần lượt AI, nạp lại đủ mức mỗi 00:00 thứ Hai (Asia/Ho_Chi_Minh), lượt thừa không chuyển sang tuần sau; khóa hết hạn thì ví dừng. Tác vụ AI phát sinh trong khóa nào thì trừ ví tuần của khóa đó theo trọng số tác vụ. Tác vụ phát sinh trong khóa mở kèm (FR-COM-08) trừ ví tuần của khóa chính. Nếu học viên cũng sở hữu riêng khóa đó còn hạn thì trừ ví của chính khóa đó. Thứ tự trừ: ví tuần của khóa → pool lượt mua thêm (FR-COM-05) → từ chối, báo hết lượt và mời mua thêm. Trước khi gọi AI hệ thống giữ chỗ lượt; xong thì trừ thật; AI lỗi thì hoàn lượt. Mọi cộng/trừ ghi sổ cái; token tiêu hao ghi vào `ai_grading_token_usage` để kiểm soát chi phí. Tác vụ AI ngoài khóa (kiểm tra đầu vào, Cam hỗ trợ) không trừ lượt, chỉ giới hạn tần suất. Số lượt mỗi tuần của từng khóa và trọng số: BQ-04. Bài viết/nói do giáo viên giao trong khóa có lớp **không trừ lượt tuần** của học viên (D-115); có giới hạn riêng hay không tính lượt: BQ-19. Clip phản xạ (D-248): mỗi vòng chấm bước viết và lần chấm cả clip là một tác vụ có trọng số riêng, chỉnh được; bước tập nói không trừ lượt. |
| **FR-AI-05** | Chấm phát âm từng từ | Học viên đọc một từ trong popup giải nghĩa (FR-LMS-02) hoặc trong câu Đọc to từ (FR-EX-04). Âm thanh gửi lên máy chủ để mô hình nhận dạng âm vị chấm, không lưu lại, không trừ lượt AI, giới hạn tần suất (D-242). Hệ thống tính điểm GOP theo từng âm so với chuỗi âm chuẩn của từ, trả điểm cả từ, điểm từng âm và âm bị đọc nhầm. Phiên âm hiện cho học viên là IPA giọng Mỹ có dấu nhấn (D-241). |
| **FR-AI-06** | Cam gợi ý khi luyện tập | Ở chế độ Luyện tập IELTS, Cam hiện bong bóng gợi ý theo dạng câu; gợi ý dài chuyển thành popup; học viên thu gọn được Cam. Gợi ý ưu tiên soạn sẵn theo câu; chỉ gọi AI khi chủ dự án duyệt. Không có ở chế độ Mô phỏng thi và kiểm tra đầu vào. |
| **FR-AI-07** | Trợ lý AI (Cam) hỏi đáp học tập | Cam trả lời câu hỏi về bài học bằng câu hỏi soạn sẵn theo từng bài tập (theo thiết kế Figma mục "Trợ lý AI"). Học viên chọn câu hỏi trong danh sách; Cam trả lời theo nội dung soạn sẵn do Phòng Đào tạo nhập. Không gọi AI, không trừ lượt. Câu hỏi ngoài danh sách: Cam thông báo chưa trả lời được. |

## **PHÂN HỆ 6: THƯƠNG MẠI & QUẢN LÝ GÓI HỌC (MODULE 6: E-COMMERCE & PAYMENTS)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-COM-01** | Quản lý Giỏ hàng & Đơn hàng | Hỗ trợ mua từng khóa học (tự học hoặc có lớp) theo một trong các mức thời hạn admin đã cấu hình cho khóa đó (D-127), hoặc mua gói lượt AI (FR-COM-05). Mỗi khóa có danh sách mức thời hạn (số tháng hoặc ngày, giá, bật/tắt bán); học viên chọn một mức khi mua; số khóa và các mức không cố định. Khóa có lớp mua trên app/web hoặc qua tư vấn viên và link kích hoạt (D-107); mua xong được học phần tự học ngay, thời hạn phần tự học tính từ lúc mua, phần lớp theo lịch lớp (D-110), học viên vào danh sách chờ xếp lớp (FR-CLS-02). Không bán combo tự ghép; gói bán được mở kèm khóa khác (FR-COM-08). Không hoàn tiền. Giá từng mức thời hạn: BQ-01. |
| **FR-COM-02** | Thanh toán trực tuyến | Tạo đơn hàng và thanh toán qua interface `PaymentGateway`; webhook đối soát tự động kích hoạt trong vòng 3 giây không cần can thiệp thủ công. Cổng thật (VietQR / PayOS / VNPay / MoMo) chưa chốt, chờ Kế toán, làm cuối; trong lúc chờ dùng cổng giả lập. |
| **FR-COM-03** | Phân quyền & Kích hoạt bản quyền | Cập nhật trạng thái `PAID` trên hệ thống, mở khóa toàn bộ quyền truy cập nội dung bài giảng, bài tập, bài thi của khóa đã mua và tạo ví tuần lượt AI của khóa. Khóa mở sẵn kèm theo được cấp trong cùng giao dịch, không tạo ví riêng (FR-COM-08). |
| **FR-COM-04** | Kích hoạt bằng link | Admin tạo, xem và thu hồi link kích hoạt gắn với một sản phẩm, có số lượt dùng tối đa và ngày hết hạn. Người dùng đã đăng nhập, đã xác thực email, kích hoạt một lần cho mỗi link và nhận đúng thời hạn, lượt AI của sản phẩm mà không cần thanh toán. |
| **FR-COM-05** | Gói lượt AI mua thêm | Học viên mua gói 10, 20, 50, 100, 200 hoặc 500 lượt; lượt cộng vào pool của tài khoản, không reset theo tuần, ghi sổ cái. Giá từng mức và hạn dùng của pool: BQ-03. |
| **FR-COM-06** | Gia hạn khóa | Học viên mua lại khóa đang còn hạn để gia hạn. Thời hạn mới cộng dồn vào hạn đang còn (D-33). |
| **FR-COM-07** | Quản lý sản phẩm và giá | Người có quyền tạo/sửa khóa bán (tên, khóa liên kết, thời hạn, giá, số lượt/tuần), gói lượt (số lượt, giá) và bật/tắt bán. Đổi giá không ảnh hưởng đơn đã tạo. Mọi thay đổi ghi nhật ký (FR-ADM-05). Người có quyền cài khóa mở kèm cho từng gói. Đổi danh sách không ảnh hưởng đơn đã tạo. |
| **FR-COM-08** | Khóa mở kèm | **Tác nhân:** admin, học viên. Mỗi gói bán có một khóa chính và có thể có khóa mở kèm thuộc hai loại: **mở sẵn** (cấp hết khi thanh toán xong) và **học viên chọn** (chọn tối đa N khóa trong danh sách, N cấu hình theo gói). Trang gói bán và đơn hàng ghi rõ các khóa được mở kèm. **Thời hạn:** bằng hạn của khóa chính; gia hạn khóa chính thì khóa mở kèm gia hạn theo; không bao giờ rút ngắn hạn đang có. **Lượt:** dùng ví khóa chính (FR-AI-04). Đơn hàng lưu danh sách khóa mở kèm tại lúc mua. **Lỗi:** webhook gửi lại không cấp trùng; chọn khóa ngoài danh sách hoặc quá số lượng thì máy chủ từ chối; khóa mở kèm đã ngừng bán thì người đã mua vẫn học tới hết hạn. Trường hợp riêng (bài thi, khóa có lớp, người mua trước, chọn sau, link kích hoạt): BQ-25. |

## **PHÂN HỆ 7: GIỮ CHÂN & GAMIFICATION (MODULE 7: RETENTION & GAMIFICATION)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-RET-01** | Chuỗi ngày học liên tục (Streak) | Đếm số ngày học viên hoàn thành ít nhất 1 bài học/bài tập mỗi ngày; hiển thị huy hiệu ngọn lửa Streak tại vị trí nổi bật trên thanh điều hướng. |
| **FR-RET-02** | Điểm kinh nghiệm (XP) & Danh hiệu | Thưởng XP sau mỗi bài học hoàn thành; tích lũy XP để thăng hạng danh hiệu học tập (Tập sự, Tự tin, Chuyên gia). |
| **FR-RET-03** | Thông báo đẩy thông minh | Gửi thông báo đẩy qua Web Push (VAPID) / Mobile Push (FCM) nhắc nhở lúc 20:00 nếu chưa duy trì chuỗi Streak, thông báo khi bài viết đã được AI chấm xong, hoặc khi nhân viên trả lời ticket. Khi việc chấm của một lượt bài tập xong, học viên nhận một thông báo cho cả lượt (D-149). Học viên bật/tắt thông báo đẩy theo 4 nhóm: Nhắc học, chuỗi ngày và bài đến hạn; Kết quả chấm và nhận xét; Xếp lớp và thay đổi lịch; Đơn hàng và hỗ trợ. Mặc định bật hết; tắt nhóm chỉ chặn thông báo đẩy, danh sách trong ứng dụng vẫn ghi đủ (D-200). |
| **FR-RET-04** | Trang chủ học viên | Hiện khóa đang học, lộ trình và **Việc hôm nay**: tối đa 3 việc kế tiếp theo thứ tự lộ trình, kèm số việc đã xong trong ngày theo giờ Việt Nam (D-51). Cam chào và nhắc theo thứ tự ưu tiên: bài đang làm dở, chuỗi ngày học, khóa sắp hết hạn, thông báo chưa đọc. |
| **FR-RET-05** | Huy hiệu | Học viên nhận huy hiệu khi đạt mốc về: chuỗi ngày học dài nhất, số bài giảng đã xem xong, số Topic đã xem xong, số bộ bài tập đã nộp, số bộ đạt điểm tuyệt đối. Có thanh tiến độ tới mốc; huy hiệu đã đạt không bị thu hồi. Tên, mô tả và mốc cấu hình được. |
| **FR-RET-06** | Bảng xếp hạng | Xếp hạng theo XP trong tuần (thứ Hai đến Chủ nhật, giờ Việt Nam), toàn hệ thống hoặc trong một lớp học viên đang học. Bằng XP thì cùng hạng; chỉ người có XP trong tuần mới lên bảng; hiện số người đứng đầu theo cấu hình (mặc định 50) và hạng của chính học viên. Học viên chọn ẩn tên thì người khác thấy "Học viên ẩn danh". Xem lớp mình không học thì trả 404. |

## **PHÂN HỆ 8: CỔNG QUẢN TRỊ NỘI DUNG CMS (MODULE 8: ADMIN CMS PORTAL)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-ADM-01** | Quản lý Khóa học & Bài giảng | Cho phép tạo Level, Topic, upload video trực tiếp lên MinIO hoặc dán mã nhúng YouTube, tải lên và đồng bộ file phụ đề VTT/SRT. Quản lý danh mục khóa, phần học và thứ tự các mục (FR-LMS-06). |
| **FR-ADM-02** | Quản lý & Import ngân hàng câu hỏi | Kế thừa công cụ import hàng loạt từ file Excel/Word của `pps-education`, hỗ trợ cấu hình gắn thẻ yếu tố ngữ pháp và thiết lập đáp án tự động. Soạn và xem trước câu hỏi cho đủ các dạng FR-EX-04, FR-EX-05. Văn bản giàu định dạng (TipTap), ảnh với kích thước hiển thị riêng từng câu, nhóm câu dùng chung bài đọc hoặc audio. Nhập hàng loạt có xem trước lỗi từng dòng, gợi ý câu trùng, hoàn tác cả lần nhập; sửa câu đã có lượt làm qua soạn tay (tăng phiên bản đáp án, chấm lại); nhập lại để cập nhật thì báo lỗi ở dòng có câu đã có lượt làm (D-205); câu bị gỡ khi hoàn tác thì ẩn, không xóa lịch sử học viên. |
| **FR-ADM-03** | Báo cáo & Thống kê Doanh thu | Dashboard thời gian thực theo dõi số lượng người dùng mới, tỷ lệ chuyển đổi Freemium sang Paid, doanh thu theo gói học và chi phí tiêu thụ token AI. Báo cáo cho Kế toán: BQ-12. |
| **FR-ADM-04** | Phân quyền hybrid | Quyền là đơn vị nhỏ nhất, mã dạng `module.action`, nhóm theo module, mỗi quyền có một câu mô tả tiếng Việt. Role là tập quyền, lưu trong DB, tạo thêm được. Nhân sự có nhiều role và có thể được cấp thêm (GRANT) hoặc chặn (REVOKE) từng quyền riêng, có ngày hết hạn tùy chọn. Quyền hiệu lực = hợp quyền các role − REVOKE còn hạn + GRANT còn hạn; thay đổi có hiệu lực ở lần gọi API kế tiếp. Không được xóa quyền quản trị cuối cùng. Mô hình như `pps-education` nhưng gọn hơn (khoảng 30–40 quyền). Ma trận role mặc định: `docs/ba/use-cases.md` mục 7.1. Thêm role Trợ giảng, Quản lý đào tạo và quyền `class.manage` (giáo vụ), `class.teach` (giáo viên, trợ giảng, chỉ trong lớp được phân công), `report.teaching` (xem báo cáo số buổi dạy); thay ma trận D-37 cho Giáo viên (D-99, D-109). Người có quyền `rbac.manage` tạo nhân sự: họ tên, tên đăng nhập, email (không bắt buộc, nếu có phải xác thực), một hoặc nhiều role, không gồm role Học sinh; hệ thống sinh mật khẩu, hiện một lần cho người tạo, dùng được ngay. Không có xóa nhân sự: người nghỉ việc thì khóa tài khoản (FR-ADM-07). Tạo nhân sự phải nhập lý do và ghi nhật ký (FR-ADM-05), nhật ký không chứa mật khẩu. Phân quyền từng nhân sự làm ở màn Tài khoản (D-234, D-235). Sửa được tên và quyền của role, không đổi mã; chỉ xóa được role tự tạo khi không còn ai mang, role mặc định không xóa được; mọi thao tác nhập lý do và ghi nhật ký (D-222). |
| **FR-ADM-05** | Nhật ký thao tác nội bộ | Ghi ai, lúc nào, thao tác, đối tượng, giá trị trước/sau và lý do cho mọi thay đổi của nhân sự nội bộ. Không sửa, không xóa được. Lọc theo người, đối tượng, ngày. |
| **FR-ADM-06** | Quản lý đề thi, đề đầu vào, bảng quy đổi | Biên tập viên tạo đề (loại: đầu vào / thi khóa / luyện tập), chọn kỹ năng, phần, dạng câu, nhập câu hỏi, audio, bài đọc, hình, cấu hình thời gian từng phần và chế độ tạm dừng, nhập bảng quy đổi band, xem trước rồi xuất bản. Đề đã có người làm thì sửa đáp án phải chấm lại; không xóa đề, chỉ ngừng xuất bản. Bảng quy đổi đặt theo bộ và theo từng kỹ năng, mỗi dòng "từ X% thì band Y" (D-167). Đề đầu vào chọn dạng IELTS hoặc CEFR khi tạo, không đổi sau đó; đề CEFR có bảng quy đổi trình độ riêng (D-254, D-255). |
| **FR-ADM-07** | Quản lý tài khoản | Admin (quyền `user.lock`, chỉ gán cho Admin) xem danh sách học viên và nhân sự, tìm theo tên đăng nhập, email hoặc tên, lọc theo role và trạng thái (D-208); khóa hoặc mở khóa tài khoản. Khóa bắt buộc nhập lý do, mở khóa không cần lý do; mọi thao tác ghi nhật ký (FR-ADM-05). Không tự khóa chính mình, không khóa admin cuối cùng còn hoạt động. Tài khoản bị khóa bị đăng xuất ngay (thu hồi mọi phiên) và không đăng nhập được, kể cả qua Google; quyền học và hạn khóa giữ nguyên (D-184). Tài khoản học viên đã tự xóa (FR-AUTH-05) hiện trạng thái Đã xóa, tìm theo email gốc, chỉ xem: không khóa, mở khóa được; thao tác hỗ trợ (FR-SUP-03) như tặng lượt, mở khóa, gửi lại email xác thực bị từ chối (409 `account_deleted`) (D-207). Nhân sự và học viên ở chung một màn Tài khoản, chia tab Tất cả, Nhân sự, Học viên; người chỉ có `rbac.manage` chỉ xem được nhân sự (D-235). Sửa tài khoản: họ tên, tên đăng nhập, email; đổi email thì mọi phiên và link email cũ hết hiệu lực, email mới phải xác thực lại. Đặt lại mật khẩu: hệ thống sinh mật khẩu mới, hiện một lần cho admin để giao lại, mọi phiên cũ bị thu hồi; học viên nhận mật khẩu tạm 14 ngày và phải tự đặt mật khẩu mới, nhân sự nhận mật khẩu dùng được ngay; tài khoản đang khóa phải mở khóa trước. "Quên mật khẩu" qua email vẫn do người dùng tự làm. Sửa và đặt lại mật khẩu cần quyền `user.lock`, với tài khoản nhân sự cần thêm `rbac.manage`; không áp dụng cho chính mình và tài khoản đã xóa; bắt buộc nhập lý do và ghi nhật ký, nhật ký không chứa mật khẩu (D-233). |
| **FR-ADM-08** | Thư viện media | Ảnh, audio, video và link YouTube dùng chung cho câu hỏi và bài giảng, đổi tên được. Ảnh tải lên tự đổi sang WebP và thu nhỏ, bỏ bản gốc và EXIF (D-134). Video tải lên là mp4, giới hạn dung lượng chỉnh được (D-156, D-171). Khi nhập câu hỏi hàng loạt, link ảnh và audio ngoài được tải về thư viện (D-204). |

## **PHÂN HỆ 9: THI (MODULE 9: EXAMS)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-EXAM-01** | Mô phỏng thi IELTS trên máy | Giao diện thi trên máy cho 4 kỹ năng; đồng hồ theo giờ máy chủ, không tạm dừng, không có gợi ý Cam; xem lại trước khi nộp, xác nhận nộp; hết giờ máy chủ tự nộp. Đáp án chỉ trả sau khi nộp. |
| **FR-EXAM-02** | Bài kiểm tra của khóa | Mỗi khóa có **nhiều bài kiểm tra**: kiểm tra chương (cuối mỗi unit) và kiểm tra cuối khóa (D-118). Kiểm tra chương: admin cài số lần làm lại và thời gian cho từng bài; phải nộp mới mở unit sau khi khóa bật học tuần tự (D-124). Kiểm tra cuối khóa theo quy tắc dưới đây. Mỗi khóa có bài thi riêng do Phòng Đào tạo soạn (không dùng đề sách có bản quyền); chỉ học viên đã mua khóa còn hạn mới được thi, học thử không được thi. Writing/Speaking chấm AI và trừ ví tuần của khóa. Kết quả: band từng kỹ năng, band tổng, xem lại đáp án. Bài thi mở khi học viên học xong một tỷ lệ của khóa, mặc định 80%; số lần thi lại mặc định 0; cả hai chỉnh được. Không cấp chứng nhận (D-30). |
| **FR-EXAM-03** | Quy đổi điểm | Quy đổi theo thang điểm của chương trình (D-105); quy tắc dưới đây áp dụng cho chương trình IELTS. Mỗi kỹ năng có điểm % rồi đổi sang band theo bảng của kỹ năng đó, do Phòng Đào tạo nhập và sửa được (FR-ADM-06). Điểm % của Viết lấy theo 4 tiêu chí; của Nói bằng band chia band tối đa. Kỹ năng chưa có bảng thì chỉ hiện %; riêng Viết ở đề thi dùng bảng mặc định theo thang band IELTS 0–9. Bộ luyện tập không có band Viết trừ khi người soạn đặt bảng. Còn câu đang chấm thì band của kỹ năng đó và band tổng chờ (D-167, D-199, D-203). Band tổng = trung bình band các kỹ năng có bảng, làm tròn theo quy tắc IELTS (lẻ 0,25 lên 0,5; lẻ 0,75 lên số nguyên kế tiếp). |

## **PHÂN HỆ 10: HỖ TRỢ HỌC VIÊN (MODULE 10: STUDENT SUPPORT)**

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-SUP-01** | Chatbox Cam trả lời hỗ trợ | Học viên hỏi trong chatbox của app/web; Cam trả lời câu đơn giản dựa trên FAQ nội bộ và dữ liệu tài khoản của chính học viên (khóa, hạn, đơn gần nhất, lượt còn lại). Câu hỏi về tiền, lỗi thanh toán hoặc Cam không chắc thì Cam đề nghị gặp nhân viên. Cam không được hứa hoàn tiền, cộng lượt, đổi khóa. Không trừ lượt AI, giới hạn tần suất riêng. Kênh ngoài app: Zalo, hotline. Nguồn FAQ và quyền của khách: BQ-09. |
| **FR-SUP-02** | Ticket và chat với nhân viên | Học viên bấm "Gặp nhân viên" thì hệ thống tạo ticket kèm lịch sử chat với Cam; nhân viên nhận xử lý và chat với học viên trong cùng chatbox theo thời gian thực; học viên nhận thông báo đẩy khi có trả lời. Ngoài giờ làm việc: báo thời gian phản hồi dự kiến và gợi ý Zalo/hotline. Ticket có 3 trạng thái: Mới, Đang xử lý, Đã đóng; mỗi ticket một nhân viên phụ trách. Chỉ học viên đã đăng nhập tạo ticket và chat được; khách dùng Zalo, hotline (D-128, chờ Ban Giám đốc xác nhận). |
| **FR-SUP-03** | Công cụ nhân viên hỗ trợ | Nhân viên tra cứu học viên (email, tên, mã đơn); xem khóa, hạn, đơn, lượt, ticket; kích hoạt khóa thủ công khi lỗi thanh toán; cộng lượt bù; mở khóa tài khoản; gửi lại email xác thực. Mỗi thao tác thay đổi dữ liệu bắt buộc nhập lý do và ghi nhật ký (FR-ADM-05). Không xem doanh thu tổng. |
| **FR-SUP-04** | Cài đặt hỗ trợ | Admin (quyền `support.configure`) nhập giờ làm việc, thời gian phản hồi dự kiến, Zalo và hotline. Hệ thống dùng các thông tin này khi học viên yêu cầu hỗ trợ ngoài giờ (D-128). |

## **PHÂN HỆ 11: LỚP HỌC & GIẢNG DẠY (MODULE 11: CLASSES & TEACHING)**

Chỉ áp dụng cho khóa có lớp. Mọi thao tác của giáo viên, trợ giảng chỉ trong lớp mình đang được phân công (NFR-SEC-05).

| Mã Yêu Cầu | Tên Chức Năng | Mô Tả Nghiệp Vụ & Quy Tắc Thực Thi |
| :---- | :---- | :---- |
| **FR-CLS-01** | Tạo và sửa lớp | Giáo vụ tạo lớp cho một khóa có lớp: tên, ngày bắt đầu, ngày kết thúc, hình thức (online/offline), sĩ số tối đa. Mỗi lớp có ngày bắt đầu riêng, không có khái niệm đợt riêng (D-120). Lỗi: khóa không phải khóa có lớp, ngày kết thúc trước ngày bắt đầu, sĩ số ≤ 0 thì từ chối. Không xóa lớp đã có học viên; chỉ đóng lớp. |
| **FR-CLS-02** | Danh sách chờ xếp lớp | Học viên đã mua khóa có lớp mà chưa có lớp hiện ở danh sách chờ của giáo vụ, kèm ngày mua. Trong lúc chờ, học viên học phần tự học (D-110). Hệ thống không thu thập giờ rảnh của học viên; giờ học do tư vấn viên thống nhất trước khi bán (D-244). Học viên đã học xong một lớp của khóa không ở danh sách chờ; khi giáo vụ bật cài đặt cho xếp lại thì người đã học xong mà quyền học còn hạn hiện lại kèm tên lớp đã học xong (D-246). |
| **FR-CLS-03** | Xếp, chuyển, rút học viên | Giáo vụ xếp học viên vào lớp của đúng khóa; chuyển sang lớp khác cùng khóa; rút khỏi lớp. Một học viên chỉ có một lớp đang học mỗi khóa. Học viên nhận thông báo khi được xếp hoặc chuyển (trong app và thông báo đẩy; chưa gửi email). Xếp nhiều người: giáo vụ tích nhiều học viên cùng khóa ở danh sách chờ (tối đa 50 người một lần) rồi xếp vào một lớp; toàn bộ hoặc không, một người lỗi thì không xếp ai và báo từng người bị từ chối kèm lý do, lớp không đủ chỗ cho cả nhóm thì báo số chỗ còn trống (D-243). Khi chọn lớp, mỗi lớp hiện lịch tuần lấy từ các buổi nhóm sắp tới (thứ, giờ bắt đầu và kết thúc; chưa có buổi thì ghi chưa có lịch), giáo viên chính đang phụ trách, ngày bắt đầu và kết thúc, số chỗ còn trống (D-244). Lỗi: lớp đầy, lớp đã đóng, học viên chưa mua khóa hoặc khóa hết hạn, tài khoản đã xóa, học viên đã học xong một lớp của khóa khi cài đặt cho xếp lại đang tắt thì từ chối; xếp lẻ và xếp nhiều người dùng chung quy tắc (D-246). Lịch sử xếp, chuyển được giữ. |
| **FR-CLS-04** | Phân công giáo viên, trợ giảng | Giáo vụ gán một giáo viên chính và một hoặc nhiều trợ giảng cho lớp, có ngày bắt đầu và kết thúc phụ trách. Mỗi lớp có đúng một giáo viên chính đang phụ trách. Đổi người: kết thúc phân công cũ, tạo phân công mới; người cũ mất quyền với lớp ngay. |
| **FR-CLS-05** | Bảng tiến độ lớp | Giáo viên, trợ giảng, giáo vụ xem từng học viên: % hoàn thành bài giảng, unit hiện tại, bài được giao đã nộp/chưa nộp/nộp trễ, điểm trung bình, điểm kiểm tra chương, tỷ lệ chuyên cần. Đánh dấu học viên tụt lại khi có một trong các dấu hiệu: quá hạn chưa nộp bài được giao, vắng nhiều buổi, unit đang học chậm hơn lớp, điểm thấp; giáo vụ cài ngưỡng theo khóa (D-124). |
| **FR-CLS-06** | Mở sớm unit | Giáo viên, trợ giảng mở một unit cho cả lớp hoặc từng học viên, bỏ qua điều kiện học tuần tự (D-122). Ghi người mở, thời điểm. Không áp dụng cho khóa tắt học tuần tự. |
| **FR-CLS-07** | Báo cáo số buổi dạy | Kế toán, giáo vụ xem số buổi và tổng giờ dạy của từng giáo viên, trợ giảng theo khoảng ngày, tách buổi nhóm và kèm 1-1. Chỉ đếm buổi đã điểm danh. Xuất được file. Báo cáo hiện các buổi bị sửa điểm danh sau lần xuất trước để Kế toán đối chiếu. Hệ thống không tính lương (D-111). |
| **FR-CLS-08** | Cấp tài khoản và xếp lớp cho học viên trường liên kết | Giáo vụ (quyền `student.provision`) nhập danh sách học viên từ file Excel theo mẫu (tên đăng nhập bắt buộc; email, ngày sinh không bắt buộc; họ tên bắt buộc với tài khoản mới; D-208; tối đa 500 dòng, 2 MB) hoặc thêm từng người bằng form, chọn một khóa, hạn học (ngày, sau hôm nay, tối đa 5 năm) và một lớp của khóa đó (không bắt buộc; chỉ khóa có lớp). Bước xem trước chưa ghi gì, báo từng dòng: tạo tài khoản mới, dùng tài khoản đã có, hay lỗi kèm lý do. Xác nhận thì với mỗi dòng: tạo tài khoản học viên (chờ thiết lập, FR-AUTH-04) nếu tên đăng nhập chưa có; cấp quyền học khóa đến hết ngày đã chọn (giờ Việt Nam), không bao giờ rút ngắn hạn đang có; xếp vào lớp nếu đã chọn. Nhập lại cùng tên đăng nhập không tạo trùng, không đổi mật khẩu tài khoản đã có, chạy lại cùng file không đổi gì thêm. Cách giao thông tin đăng nhập chọn theo lô: mặc định gửi email mời đặt mật khẩu (mọi dòng phải có email); hoặc mật khẩu tạm do hệ thống sinh, chỉ hiện một lần trong kết quả để tải file, không lưu bản rõ. Có tùy chọn cấp lại thông tin đăng nhập cho tài khoản đã cấp mà chưa thiết lập. Chế độ ghi: mặc định có dòng lỗi thì không ghi gì; hoặc bỏ qua dòng lỗi. Mỗi lô ghi một dòng nhật ký (FR-ADM-05), không chứa mật khẩu. Giáo vụ cấp lại mật khẩu tạm cho một học viên theo tên đăng nhập (dùng khi học viên quên mật khẩu mà không có email): mật khẩu cũ và mọi phiên mất hiệu lực, tài khoản về chờ thiết lập, mật khẩu chỉ hiện một lần, ghi nhật ký (D-208). Lỗi: tên đăng nhập sai quy tắc, thiếu hoặc trùng trong file, email sai hoặc trùng trong file, email đã thuộc tài khoản khác, dòng của tài khoản đã có mà email khác email của tài khoản, gửi email mời cho dòng không có email, thiếu họ tên, ngày sinh không hợp lệ, email thuộc tài khoản nhân sự hoặc tài khoản bị khóa, học viên đang học lớp khác cùng khóa, lớp không thuộc khóa, lớp đã đóng hoặc không đủ chỗ cho cả lô thì từ chối (D-206). |
| **FR-CLS-09** | Danh sách người dạy | Giáo vụ xem danh sách tài khoản có vai trò giáo viên hoặc trợ giảng đang hoạt động (không gồm tài khoản bị khóa, đã xóa): họ tên, tên đăng nhập, vai trò; các lớp đang mở đang phụ trách kèm vai trò trong lớp (chính hoặc trợ giảng); số buổi dạy trong tuần hiện tại (giờ Việt Nam, gồm buổi nhóm và kèm 1-1, không tính buổi đã hủy); khung giờ dạy lặp lại trong 4 tuần tới. Tìm theo tên, lọc theo vai trò; người ít buổi nhất đứng trước. Chọn một người thì mở lịch học đã lọc theo người đó. Chỉ để xem; phân công vẫn làm ở lớp (FR-CLS-04). Không có ngưỡng quá tải (D-245). |
| **FR-SES-01** | Lịch buổi học nhóm | Giáo vụ hoặc giáo viên của lớp tạo buổi học: ngày giờ bắt đầu, kết thúc, người dạy. Buổi online có link Meet/Zoom do người tạo dán; buổi offline chỉ có thời gian (D-106, D-124). Tạo lặp theo tuần trong khoảng ngày của lớp. Lỗi: buổi nằm ngoài ngày của lớp, giờ kết thúc trước giờ bắt đầu, buổi online thiếu link thì từ chối. |
| **FR-SES-02** | Buổi kèm 1-1 | Giáo vụ xếp buổi kèm cho một học viên với một trợ giảng của lớp; cùng quy tắc giờ, link như FR-SES-01 (D-108). |
| **FR-SES-03** | Đổi, hủy buổi và nhắc lịch | Giáo vụ hoặc giáo viên của lớp đổi giờ, đổi link, hủy buổi; học viên liên quan nhận thông báo. Nhắc lịch trước giờ học theo mốc admin cài (D-124). Cài đặt giáo vụ có thêm công tắc cho xếp lại học viên đã học xong (mặc định tắt); mỗi lần đổi ghi nhật ký (D-246). Không đổi được buổi đã điểm danh. Người dạy của buổi cũng nhận nhắc lịch cùng mốc với học viên (D-181). |
| **FR-SES-04** | Điểm danh tay | Giáo viên, trợ giảng điểm danh từng học viên của buổi: có mặt, vắng, đi muộn, vắng có phép (D-100). Học viên không tự điểm danh. Sửa được điểm danh không giới hạn thời gian; mỗi lần sửa ghi người sửa, thời điểm, giá trị cũ (D-124). Lỗi: điểm danh buổi chưa diễn ra thì từ chối. |
| **FR-ASG-01** | Giao bài | Giáo viên, trợ giảng chọn bài đã soạn và xuất bản cho khóa (bài tập sẵn, luyện tập, bài viết/nói AI chấm) và giao cho cả lớp hoặc một số học viên, kèm hạn nộp (D-112). Không giao trùng cùng bài, cùng lớp, cùng hạn. Học viên nhận thông báo. Không có bài giáo viên tự soạn, không nộp file. Bài nằm ở unit chưa mở thì mở riêng bài đó cho người được giao, không mở cả unit (D-124). Lỗi: bài chưa xuất bản, hạn ở quá khứ, học viên không thuộc lớp thì từ chối. |
| **FR-ASG-02** | Làm và nộp bài được giao | Học viên làm như bài thường; bài viết/nói không trừ lượt tuần (FR-AI-04). Nộp sau hạn vẫn chấm, đánh dấu trễ (D-121). Nhắc hạn trước khi hết hạn. Bài giao bị hủy thì không làm tiếp được và không hiện trong danh sách; học viên đã nộp vẫn xem được kết quả (D-153). |
| **FR-ASG-03** | Điểm và nhận xét | Điểm AI hiện cho học viên ngay (D-113). Giáo viên, trợ giảng sửa điểm và viết nhận xét; mỗi lần sửa tạo bản ghi mới, giữ lịch sử, điểm cuối là bản mới nhất. Học viên nhận thông báo khi có điểm sửa hoặc nhận xét. Giáo viên, trợ giảng của lớp xem từng câu trả lời, đọc bài viết và nghe ghi âm còn trong thời hạn lưu của học viên đã nộp (D-141, D-174). Điểm sửa là điểm chính thức, Đạt/Chưa đạt tính lại; điểm Cam chấm giữ để tra, hồ sơ năng lực không đổi (D-166, D-168). Điểm Nói sửa theo bước 0,5 (D-170). Bài giao đã hủy thì khóa mọi thao tác chấm (D-169). |
| **FR-ASG-04** | Theo dõi bài được giao | Giáo viên xem theo từng bài: ai đã nộp, chưa nộp, nộp trễ, điểm. |

# **5\. ĐẶC TẢ YÊU CẦU PHI CHỨC NĂNG (NON-FUNCTIONAL REQUIREMENTS \- NFR)**

## **5.1 Hiệu năng & Khả năng đáp ứng (NFR-PERFORMANCE)**

* **NFR-PERF-01:** Thời gian phản hồi API trung bình cho các tác vụ tra cứu dữ liệu và nộp bài trắc nghiệm \$\\le 200\\text{ms}\$ ở điều kiện tải 1.000 người dùng đồng thời (CCU). Chủ dự án kiểm chứng bằng load test trước ra mắt; nghĩa của "1.000 người dùng": BQ-05.  
* **NFR-PERF-02:** Thời gian khởi chạy phát video (buffer latency) \$\\le 1.0\\text{s}\$.  
* **NFR-PERF-03:** Thời gian AI trả về kết quả chấm bài viết tự luận \$\\le 3\\text{–}5\\text{s}\$; trong thời gian chờ, giao diện bắt buộc hiển thị animation tiến độ trực quan.  
* **NFR-PERF-04:** Bài được giao có hạn chung: hàng đợi chấm AI chịu được 50 lớp × 30 học viên nộp bài viết/nói cùng hạn, mọi bài có điểm trong 30 phút sau khi nộp (D-124); có load test chứng minh. Liên quan Q-25 (năng lực máy chấm nói).

## **5.2 Bảo mật & Toàn vẹn dữ liệu (NFR-SECURITY)**

* **NFR-SEC-01:** Toàn bộ mật khẩu người dùng phải được băm bằng thuật toán `BCrypt` với độ phức tạp salt rounds \$\\ge 12\$.  
* **NFR-SEC-02:** Bảo vệ bản quyền video: Video lưu trên MinIO chỉ được phân phối qua Pre-signed URL có thời hạn hiệu lực tối đa 120 phút; chặn tải trực tiếp và chặn nhúng ngoài domain hệ thống.  
* **NFR-SEC-03:** Áp dụng cơ chế Rate Limiting trên các endpoint AI (tối đa 5 request/phút/user) nhằm ngăn chặn hành vi spam và khai thác tài nguyên.  
* **NFR-SEC-04:** Tuân thủ tiêu chuẩn an toàn OWASP Top 10 (chống SQL Injection, XSS, CSRF, Broken Access Control).  
* **NFR-SEC-05:** Phân quyền theo lớp: mọi API của Phân hệ 11 kiểm tra người gọi đang được phân công lớp đó, hoặc có quyền giáo vụ; học viên chỉ đọc lớp mình đang học. Có test tự động chứng minh giáo viên lớp A không đọc, sửa được lớp B.  
* **NFR-SEC-06:** Dữ liệu người dưới 18 tuổi: lưu bằng chứng chấp thuận (thời điểm, phiên bản điều khoản, xác nhận phụ huynh đồng ý) theo D-129; tuân thủ Nghị định 13/2023 (pháp chế xác nhận).  
* **NFR-SEC-07:** Học tuần tự được kiểm ở máy chủ: nội dung chưa mở không trả video (kể cả link ký sẵn) hay câu hỏi.  
* **NFR-SEC-08:** Bảo vệ dữ liệu cá nhân: mã hóa ổ đĩa máy chủ và bản sao lưu trước khi triển khai chính thức. Danh sách chỉ hiện email đã che; trang chi tiết và file CSV hiện đủ cho người có quyền; giáo viên, trợ giảng luôn thấy bản che (D-250).

## **5.3 Độ sẵn sàng & Tin cậy (NFR-RELIABILITY & AVAILABILITY)**

* **NFR-AVAIL-01:** Độ sẵn sàng hoạt động của hệ thống đạt tối thiểu 99.5% Uptime trong tháng, ngoại trừ thời gian bảo trì định kỳ có thông báo trước.  
* **NFR-AVAIL-02:** Sao lưu dữ liệu CSDL tự động hàng ngày (Automated Daily Database Backup) và lưu trữ phân tán, cam kết RPO \$\\le 24\\text{h}\$ và RTO \$\\le 2\\text{h}\$.

## **5.4 Khả năng mở rộng (NFR-SCALABILITY)**

* **NFR-SCAL-01:** Backend Spring Boot được thiết kế hoàn toàn Stateless, hỗ trợ mở rộng ngang (Horizontal Auto-scaling) khi lượng truy cập tăng đột biến.  
* **NFR-SCAL-02:** Cấu trúc bảng và danh mục dữ liệu được thiết kế động, sẵn sàng mở rộng tiếp nhận trọn vẹn 24 Nguyên tắc vàng mà không làm thay đổi cấu trúc bảng cốt lõi.

## **5.5 Tính tiện dụng & Khả năng tiếp cận (NFR-USABILITY)**

* **NFR-USAB-01:** Giao diện đáp ứng chuẩn thiết kế Responsive 100% trên các kích thước màn hình từ 375px đến 1920px+.  
* **NFR-USAB-02:** Màu sắc và độ tương phản đạt chuẩn WCAG 2.1 AA, đảm bảo trải nghiệm học tập không gây mỏi mắt trong các phiên học kéo dài từ 30–45 phút.  
* **NFR-USAB-03:** Mỗi lỗi hệ thống trả về có mã riêng và câu thông báo tiếng Việt, tiếng Anh theo ngôn ngữ người dùng (D-249). Dịch toàn bộ giao diện làm ở đợt sau.

## **5.6 Ứng dụng di động (NFR-MOBILE)**

* **NFR-MOB-01:** App Flutter (iOS, Android) dùng chung REST API với web, đủ tính năng phía học viên như web (gồm lớp của tôi, lịch học, bài được giao), không có màn quản trị, giáo viên, giáo vụ. Làm sau web khóa tự học (D-123). Trước khi phát hành lên App Store bắt buộc có Apple Sign-in và lưu refresh token trong secure storage. Thông báo đẩy qua FCM.

# **6\. SƠ ĐỒ THỰC THỂ DỮ LIỆU CỐT LÕI (CONCEPTUAL DATA MODEL)**

Hệ thống kế thừa cấu trúc dữ liệu đã được kiểm chứng từ `pps-education` và bổ sung các thực thể phục vụ kinh doanh B2C:

* `users` & `user_profiles`: Thông tin tài khoản người dùng, mục tiêu học tập (`target_type`, `target_value`), điểm kinh nghiệm XP, chuỗi ngày học Streak.  
* `roles`, `permissions`, `role_permissions`, `user_roles`, `user_permission_overrides`: Phân quyền hybrid cho nhân sự nội bộ (FR-ADM-04).  
* `audit_logs`: Nhật ký thao tác nội bộ (FR-ADM-05).  
* `principles`: Danh mục 24 Nguyên tắc vàng (`code`: `PRIN_01` đến `PRIN_24`, `name`, `status`: ACTIVE/PLANNED).  
* `courses`, `course_levels`, `topics`, `lessons`: Cây cấu trúc tổ chức khóa học, chuyên đề và nội dung video bài giảng.  
* `question_banks`, `questions`, `question_choices`: Ngân hàng câu hỏi đa dạng loại hình (FR-EX-01..05), có cấu hình thời gian và chế độ làm bài (FR-EX-06).  
* `exams`, `band_conversion_tables`: Đề kiểm tra đầu vào, đề thi khóa và bảng quy đổi band (FR-ADM-06, FR-EXAM-03).  
* `placement_attempts`, `exam_attempts`: Lượt làm kiểm tra đầu vào và bài thi khóa.  
* `products`: Sản phẩm bán (khóa theo thời hạn, gói lượt AI) và giá (FR-COM-07).  
* `orders`, `order_items`, `payment_transactions`: Quản lý giỏ hàng, thông tin đơn hàng, giao dịch thanh toán và nhật ký webhook đối soát.  
* `user_course_enrollments`: Quản lý trạng thái, thời hạn và quyền truy cập nội dung của từng học viên.  
* `course_ai_wallets`, `ai_credit_pool`, `ai_quota_ledger`: Ví tuần theo khóa, pool lượt mua thêm và sổ cái mọi lần cộng/trừ lượt (FR-AI-04, FR-COM-05).  
* `student_exercise_attempts`, `student_answers`, `student_answer_grading`: Lịch sử làm bài (kèm trạng thái tạm dừng, thời gian còn lại), chi tiết câu trả lời và kết quả đánh giá chấm điểm.  
* `support_tickets`, `support_messages`: Ticket và tin nhắn hỗ trợ (FR-SUP-01..03).  
* `ai_grading_token_usage`: Nhật ký theo dõi mức độ tiêu thụ token của từng lượt gọi AI.  
* `programs`: Chương trình, thang điểm, quy đổi (D-105). `courses` thêm chương trình, loại khóa, cài đặt học tuần tự; `user_profiles` thêm ngày sinh và bằng chứng chấp thuận điều khoản.  
* Tên bảng đề xuất, chốt khi thiết kế (D-226..D-228): `course_categories`: danh mục khóa. `topic_sections`: phần học. `section_items`: thứ tự chung của bài giảng, thẻ từ, bộ bài tập trong phần. `vocab_decks`, `vocab_cards`: thẻ từ. `product_included_courses`: khóa mở kèm của gói bán. Bản ghi ghi danh theo khóa (D-25) thêm khóa chính, dùng cho khóa mở kèm.
* `classes`, `class_staff`, `class_members`: Lớp, phân công giáo viên/trợ giảng, học viên của lớp (FR-CLS).  
* `class_sessions`, `attendance_marks`: Buổi học (nhóm/1-1, online/offline) và điểm danh, có lịch sử sửa (FR-SES).  
* `assignments`, `assignment_targets`, `grade_overrides`: Bài được giao, người nhận, điểm giáo viên sửa (FR-ASG).  
* `unlock_overrides`: Unit hoặc bài được mở sớm (FR-CLS-06, FR-ASG-01).  
* `users` thêm trạng thái chờ thiết lập và hạn mật khẩu tạm cho tài khoản do giáo vụ cấp (FR-CLS-08, FR-AUTH-04).  
* `users` thêm trạng thái `DELETED`, thời điểm xóa và email gốc cho tài khoản học viên tự xóa (FR-AUTH-05).  
* `users` thêm tên đăng nhập duy nhất, email không bắt buộc; tài khoản đã có được đặt tên đăng nhập từ phần trước `@` của email (D-208).

Mô hình chi tiết phần lớp học: `docs/ba/lms-model.md`.

Tên bảng mới ở trên là tên khái niệm; tên vật lý chốt khi thiết kế chi tiết (`docs/system-design.md`).

# **7\. MA TRẬN TRUY VẾT YÊU CẦU (TRACEABILITY MATRIX)**

| Mã Phân Hệ | Yêu Cầu PRD Tương Ứng | Mã FR / NFR Trong SRS | Mức Độ Ưu Tiên | Giai Đoạn Triển Khai |
| :---- | :---- | :---- | :---- | :---- |
| Phân hệ 1 | Quản lý Tài khoản & Quyền Freemium | FR-AUTH-01 đến 03 | High | MVP |
| Phân hệ 2 | Q&A tư vấn, Kiểm tra đầu vào & Điều hướng | FR-GOAL-01 đến 03, FR-TEST-01 đến 02 | High | MVP |
| Phân hệ 3 | Bài giảng Video | FR-LMS-01 đến 03 | High | MVP |
| Phân hệ 4 | Bài tập Luyện tập PPS, IELTS, thời gian làm bài | FR-EX-01 đến 06 | High | MVP |
| Phân hệ 4 | Luyện thêm | FR-EX-07 | Medium | MVP |
| Phân hệ 4 | Kết quả cuối bài, hồ sơ năng lực, Luyện ép | FR-EX-08 đến 10 | High | MVP |
| Phân hệ 5 | AI Viết phát triển ý, Chấm chữa, Lượt AI theo khóa, Cam gợi ý | FR-AI-01 đến 04, FR-AI-06 | High | MVP |
| Phân hệ 5 | Trợ lý AI hỏi đáp | FR-AI-07 | Medium | MVP nếu kịp |
| Phân hệ 5 | Phát âm từng từ trên thiết bị | FR-AI-05 | High | MVP (đưa sớm, sau đợt thử nghiệm kỹ thuật) |
| Phân hệ 6 | Đơn hàng, Gói lượt, Gia hạn, Sản phẩm | FR-COM-01, 03 đến 07 | High | MVP |
| Phân hệ 6 | Cổng thanh toán thật | FR-COM-02 | Low | Khi Kế toán chốt cổng |
| Phân hệ 7 | Streak, XP, Thông báo đẩy, Trang chủ, Huy hiệu, Bảng xếp hạng | FR-RET-01 đến 06 | Medium | MVP |
| Phân hệ 8 | CMS, Phân quyền, Nhật ký, Đề thi, Tài khoản, Thư viện media | FR-ADM-01 đến 08 | High | MVP |
| Phân hệ 9 | Thi IELTS & Bài thi khóa | FR-EXAM-01 đến 03 | High | MVP |
| Phân hệ 10 | Hỗ trợ học viên | FR-SUP-01 đến 04 | High (FR-SUP-03), Medium (FR-SUP-01, 02, 04) | MVP |
| Phân hệ 3 | Học tuần tự | FR-LMS-04 | High | Web khóa tự học |
| Phân hệ 3 | Bài học theo bước | FR-LMS-05 | Chưa chốt (BQ-23) | Chưa chốt (BQ-23) |
| Phân hệ 3 | Phần học, Thẻ từ | FR-LMS-06, 07 | Chờ chủ dự án xếp | Chờ chủ dự án xếp |
| Phân hệ 6 | Khóa mở kèm | FR-COM-08 | Chờ chủ dự án xếp | Chờ chủ dự án xếp |
| Phân hệ 9 | Nhiều bài kiểm tra, quy đổi theo chương trình | FR-EXAM-02, 03 | High | Web khóa tự học |
| Phân hệ 11 | Lớp, buổi học, điểm danh, giao bài, báo cáo số buổi dạy | FR-CLS-01 đến 07, FR-SES-01 đến 04, FR-ASG-01 đến 04 | High | Web khóa có lớp |
| Phân hệ 11, Phân hệ 1 | Liên kết trường: cấp tài khoản, khóa, lớp hàng loạt; thiết lập tài khoản lần đầu | FR-CLS-08, FR-AUTH-04 | High | Web khóa có lớp |
| Phân hệ 1 | Học viên tự xóa tài khoản (soft delete) | FR-AUTH-05 | Medium | Web khóa tự học |
| Kiến trúc NFR | Hiệu năng, Bảo mật, Mở rộng 24 nguyên tắc, Mobile | NFR-PERF, NFR-SEC, NFR-SCAL, NFR-MOB | High | Toàn chu kỳ |
