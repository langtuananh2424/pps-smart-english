# PPS Smart English

| Thư mục | Công nghệ |
|---|---|
| `Web/` | React 19 + Vite + TypeScript |
| `Backend/` | Spring Boot 3.5, Java 21, Maven, Flyway |
| `Mobile/` | Flutter |
| DB | PostgreSQL 17 |

Thiết kế giao diện: [Figma PPS Smart English](https://www.figma.com/design/CYuJRLBrMAXMwlLe43uZyy/PPS-Smart-English?m=auto&t=2MJ7jl8hjpoGj9tn-1). Dữ liệu trong Figma (tên khóa, đề, đáp án) là mẫu, chỉ lấy bố cục và hành vi.

## Chạy bằng Docker Compose

```bash
cp .env.example .env     # đổi POSTGRES_PASSWORD, JWT_SECRET (>= 32 byte; giữ giá trị mẫu thì backend không khởi động)
docker compose up --build
```

- Web: http://localhost:3000 (nginx proxy `/api` sang backend)
- Backend: http://localhost:8080/actuator/health
- PostgreSQL: localhost:5432
- Redis: 127.0.0.1:6379 (bộ đếm rate limit; Redis lỗi thì backend vẫn chạy, giới hạn chuyển sang bộ nhớ)

Dev và staging khởi động với DB trống (không có dữ liệu demo); nạp dữ liệu mẫu bằng script SQL riêng khi cần. DB dev cũ đã nạp demo thì tạo lại volume (`docker compose down -v`) để Flyway không báo thiếu migration demo.

## Nhập từ điển Wiktionary (D-175)

Gợi ý nghĩa cho glossary bài giảng lấy từ bảng `dictionary_entries`. Nạp một lần từ file wiktextract JSONL (`.jsonl` hoặc `.jsonl.gz`, tải ở kaikki.org), chạy xong ứng dụng tự thoát; chạy lại thì xóa và nạp lại:

```bash
cd Backend && mvn spring-boot:run -Dspring-boot.run.arguments="--app.dictionary.import-file=/duong/dan/file.jsonl.gz --app.dictionary.import-edition=vi"
```

`import-edition`: `vi` (vi.wiktionary, nghĩa tiếng Việt trong glosses, mặc định) hoặc `en` (en.wiktionary, lấy bản dịch sang tiếng Việt, không có ví dụ).

## Chạy từng phần khi phát triển

```bash
docker compose up -d db redis            # chỉ chạy DB và Redis
cd Backend && JWT_SECRET=<chuỗi-32-byte-trở-lên> mvn spring-boot:run   # http://localhost:8080
cd Web && npm install && npm run dev    # http://localhost:5173 (proxy /api -> 8080)
```

Mobile (cần Flutter SDK **3.47.9**, cùng bản CI ghim trong `mobile-ci.yml`). Lần đầu tạo thư mục nền tảng android/ios:

```bash
cd Mobile
flutter create . --platforms=android,ios --project-name pps_smart_english
flutter run --dart-define API_BASE_URL=http://10.0.2.2:8080/api   # mặc định đã là giá trị này
```

Ghi chú Mobile (thư mục `android/` chưa có trong repo, thêm sau `flutter create`):

- Android cần quyền `<uses-permission android:name="android.permission.INTERNET"/>` trong `AndroidManifest.xml` và `android:usesCleartextTraffic="true"` ở thẻ `<application>` khi dev với `http://`; bỏ cờ này ở bản phát hành. `flutter_secure_storage` cần `minSdkVersion 23`.
- Thiết bị thật: đặt `API_BASE_URL` về IP máy dev hoặc domain staging.
- Phông Nunito chưa đóng gói (theme chỉ khai báo `fontFamily: 'Nunito'`); thêm file phông vào `assets/fonts/` và khai báo trong `pubspec.yaml` khi cần.

## Test

```bash
cd Backend && mvn verify      # cần Docker: test chạy PostgreSQL 17 thật qua Testcontainers
cd Web && npm test
cd Mobile && flutter analyze && flutter test
```

Migration mới là SQL PostgreSQL đặt ở `db/migration`. `db/migration-pg` và migration Java là di sản, không thêm mới trừ khi thật sự cần logic Java.

## CI/CD (GitHub Actions)

| Nhánh | Vai trò |
|---|---|
| `feat/*` | Làm tính năng, mở PR vào `develop` |
| `develop` | Chỉ tích hợp và chạy CI, không deploy |
| `main` | Staging: push thì build image `staging-*` và deploy |
| `production` | Bản cho người dùng: merge từ `main`, build image `prod-*` và deploy |
| `hotfix/*` | Sửa gấp, merge vào `production` rồi vào `main` |

- `backend-ci.yml`, `web-ci.yml`: chạy khi push `develop`, `feat/**`, `claude/**`, `hotfix/**` và khi có pull request (chạy trên `ubuntu-latest`).
  Push `main`/`production` không chạy riêng hai file này vì `docker-publish.yml` đã gọi chúng trước khi build. `mobile-ci.yml` vẫn chạy cả trên `main`, `production`.
- `docker-publish.yml`: sau khi CI pass, build và đẩy image `backend`, `web` lên GHCR với tag `<env>-latest` và `<env>-<sha 7 ký tự>`
  (`staging` cho `main`, `prod` cho `production`). Job `deploy` chạy trên self-hosted runner, chỉ khi repository variable `DEPLOY_ENABLED=true`;
  nó chép `docker-compose.prod.yml` vào `/opt/pps-smart-english/<môi trường>/docker-compose.yml` rồi chạy `ops/deploy/deploy.sh` với `TAG=<env>-<sha>`
  của commit (ghi đè `TAG` trong `.env`). Hai lần deploy cùng môi trường không chạy chồng (`concurrency`, không hủy lần đang chạy).
- `ops/deploy/deploy.sh` theo thứ tự:
  1. `docker compose pull`: thiếu image thì dừng ở đây, chưa đổi gì.
  2. Sao lưu DB đang chạy: `pg_dump -Fc` ra `/opt/pps-smart-english/<môi trường>/backups/pre-<thời gian UTC>-<tag đang chạy>.dump`
     (thư mục 700, chưa mã hóa để khôi phục nhanh khi migration hỏng; giữ 10 bản mới nhất, `BACKUP_KEEP`; timeout 900 giây, `BACKUP_TIMEOUT`).
     Lần deploy đầu chưa có container `db` thì bỏ qua. `pg_dump` lỗi thì dừng deploy. Bản này không thay sao lưu hằng đêm ở mục dưới.
  3. `docker compose up -d --wait` (chờ mọi service healthy, tối đa 300 giây, `HEALTH_TIMEOUT`), rồi kiểm `/actuator/health` của backend trả `UP`
     và web trả trang chủ. Không đạt thì in `docker compose ps`, 200 dòng log backend và job báo đỏ.
  4. Ghi `TAG=<tag vừa deploy>` vào `.env` (giữ nguyên các dòng khác; deploy lỗi thì `.env` vẫn giữ tag tốt gần nhất),
     ghi tag vào `deploy-history.log` trong thư mục môi trường, xóa tag image cũ của môi trường đó (giữ 3 bản gần nhất, `IMAGE_KEEP`).
  Tự kiểm: `ops/deploy/test.sh` (cần Docker); CI chạy ở `.github/workflows/deploy-ci.yml`.

Quay lại bản trước (rollback):

1. Xem tag cũ: `tail /opt/pps-smart-english/staging/deploy-history.log` (hoặc tag `staging-<sha>` trên GHCR).
2. Actions → **Docker publish & deploy** → **Run workflow**, chọn nhánh `main` (staging) hoặc `production`, điền `rollback_tag`
   (ví dụ `staging-1a2b3c4`; tag phải cùng môi trường với nhánh). Lần chạy này bỏ qua CI và build, chỉ deploy image đã có.
3. Bản mới đã chạy migration không tương thích ngược thì khôi phục DB trước, rồi mới rollback image:
   ```bash
   cd /opt/pps-smart-english/staging
   docker compose stop backend web
   docker compose exec -T db sh -c 'dropdb -U pps --force pps && createdb -U pps pps'
   docker compose exec -T db pg_restore -U pps -d pps --no-owner --exit-on-error < backups/pre-....dump
   ```
   Phải tạo lại database trống: `pg_restore --clean` chỉ xóa bảng có trong bản dump, bảng của bản mới còn sót sẽ làm lần deploy sau lỗi migration.
   Dữ liệu ghi sau thời điểm sao lưu sẽ mất.

**Quay lui về bản trước V96** (bản chưa tách `cms.manage`): bản cũ hiểu `cms.content` rộng hơn, mà V96 đã cấp quyền này cho
`TEACHER` và `TRAINING_MANAGER`. Gỡ trước khi rollback image:

```sql
DELETE FROM role_permissions WHERE permission_id = (SELECT id FROM permissions WHERE code = 'cms.content')
  AND role_id IN (SELECT id FROM roles WHERE code IN ('TEACHER', 'TRAINING_MANAGER'));
```

Deploy lại bản có V96 thì migration không chạy lại, cấp lại bằng tay:

```sql
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.code IN ('TEACHER', 'TRAINING_MANAGER') AND p.code = 'cms.content' ON CONFLICT DO NOTHING;
```

Chạy bằng `docker compose exec -T db psql -U pps -d pps` trong thư mục môi trường.

Bật lại staging bằng tay (ví dụ sau khi khởi động lại máy chủ mà container chưa lên):

```bash
cd /opt/pps-smart-english/staging   # production: /opt/pps-smart-english/production
sudo docker compose up -d
```

`TAG` trong `.env` là tag deploy healthy gần nhất (job deploy tự ghi), image tag đó còn trên máy nên compose không kéo từ GHCR,
không cần `docker login`. Nếu `.env` còn `TAG=staging-latest` (máy chủ chưa deploy lần nào kể từ khi có bước ghi `.env`),
sửa một lần bằng tag cuối trong `deploy-history.log`:

```bash
cd /opt/pps-smart-english/staging
tag="$(tail -n 1 deploy-history.log | awk '{print $2}')"
sudo sed -i "s/^TAG=.*/TAG=$tag/" .env
```

Image của tag đó đã bị xóa khỏi máy (`docker images | grep <tag>` không ra) thì compose sẽ kéo từ GHCR: chạy lại workflow với `rollback_tag`
như ở trên, hoặc đăng nhập GHCR bằng user chạy lệnh.

Chuẩn bị máy chủ (dùng chung với pps-education, không có IP tĩnh nên phải dùng self-hosted runner):

1. Đăng ký self-hosted runner cho repo này với label `pps-smart-english`.
2. Tạo `/opt/pps-smart-english/staging/.env` và `/opt/pps-smart-english/production/.env` theo `.env.example`
   (staging: `APP_ENV=staging`, `WEB_PORT=8091`; production: `APP_ENV=production`, `WEB_PORT=8090`).
   Không cần đặt `TAG`: mỗi lần deploy healthy job tự ghi `TAG=<env>-<sha>` vào `.env` để `docker compose` chạy tay dùng đúng bản đó.
   User chạy runner phải ghi được vào thư mục môi trường (job tạo `docker-compose.yml`, `backups/`, `deploy-history.log` và thay `.env` ở đó;
   `.env` giữ quyền cũ nhưng chủ sở hữu thành user chạy runner).
3. Trỏ hostname của cloudflared vào `127.0.0.1:WEB_PORT` của từng môi trường, và một hostname riêng cho MinIO vào `127.0.0.1:MINIO_PORT`
   (đặt hostname này vào `MINIO_PUBLIC_URL`; trình duyệt tải video và upload ghi âm thẳng lên đó).
4. Backend vào mạng Docker của `speaking-engine` (mặc định `speaking-engine-net`, đổi bằng `ENGINE_NETWORK`) và gọi `http://speaking-engine:8100`.
   Mỗi môi trường cần token riêng trong `ENGINE_TOKENS` của engine (xem `docs/speaking-engine-local.md` mục Thêm token mới), đặt vào `ENGINE_TOKEN`.
5. Production: đặt dữ liệu lên vùng mã hóa **trước lần deploy đầu**, theo mục "Dựng mới" ở `docs/disk-encryption.md`.
   `deploy.sh` từ chối chạy bản `prod-*` khi `.env` còn giá trị mẫu, `APP_ENV` không phải `production`, URL không phải https,
   thiếu `MAIL_HOST`, hoặc bật cổng thanh toán, AI, engine giả. Không chép `.env` của staging sang.
6. Tạo GitHub Environment `staging` và `production`, rồi đặt repository variable `DEPLOY_ENABLED=true`.
7. Admin đầu tiên: đặt `ADMIN_USERNAME` (tên đăng nhập, 3–30 ký tự: chữ không dấu, số, dấu chấm, gạch dưới), `ADMIN_PASSWORD`
   (tối thiểu 12 ký tự), tùy chọn `ADMIN_EMAIL` và `ADMIN_DISPLAY_NAME` trong `.env` của môi trường.
   Lần khởi động sau đó backend tạo tài khoản role ADMIN; có `ADMIN_EMAIL` thì email coi như đã xác thực nên không cần SMTP
   (kiểm tra: `docker compose logs backend | grep -i admin` có dòng "Đã tạo tài khoản admin", rồi đăng nhập trên web bằng tên đăng nhập).
   Tên đăng nhập đã có tài khoản thì chỉ gán thêm ADMIN khi `ADMIN_PASSWORD` khớp mật khẩu của tài khoản đó, không bao giờ đổi mật khẩu;
   cấu hình sai (thiếu `ADMIN_USERNAME`, tên sai luật, email sai, mật khẩu ngắn) thì backend không khởi động và job deploy báo lỗi
   (lý do nằm trong `docker compose logs backend`). Sau khi đăng nhập được, nên đổi mật khẩu trong ứng dụng và xóa `ADMIN_PASSWORD` khỏi `.env`.

## Sao lưu CSDL (NFR-AVAIL-02, thiết kế: docs/system-design.md mục 8.2)

Script ở `ops/backup/`, chạy bằng cron trên máy chủ (compose prod chỉ được chép riêng file compose nên không đặt script vào đó). Mỗi đêm: `pg_dump -Fc` trong container `db`, mã hóa bằng `age` ngay trên đường ống (không có file thô trên đĩa), lưu `/mnt/pps-backup/pps-YYYYmmdd-HHMMSS.dump.age`, giữ 7 ngày + 4 tuần gần nhất.

Cài đặt (một lần, trên máy chủ):
1. `apt install age util-linux` (cần `flock`, `timeout`, Docker). Sinh cặp khóa ở máy cá nhân: `age-keygen -o key.txt`; chỉ đưa **khóa công khai** (`age1...`) lên server, cất `key.txt` ngoài server.
2. Chép `ops/backup` vào `/opt/pps-smart-english/ops/backup`, tạo `/opt/pps-smart-english/backup.env` (quyền 600):
   ```
   BACKUP_AGE_RECIPIENT=age1...
   COMPOSE_DIR=/opt/pps-smart-english/production
   # tùy chọn: BACKUP_DIR (mặc định /mnt/pps-backup), BACKUP_TIMEOUT (3600 giây), BACKUP_MAX_AGE_HOURS (26)
   BACKUP_R2_ENABLED=false   # true khi chủ dự án cho phép (Q-26); cần thêm aws cli và
   # BACKUP_R2_BUCKET, BACKUP_R2_ENDPOINT, BACKUP_R2_ACCESS_KEY_ID, BACKUP_R2_SECRET_ACCESS_KEY (khóa chỉ có quyền ghi)
   ```
3. Chép `ops/backup/pps-backup.cron` vào `/etc/cron.d/pps-backup`. Thiếu `BACKUP_AGE_RECIPIENT` thì job dừng lỗi, không tạo file.

Theo dõi: `check.sh` trả mã 1 khi quá 26 giờ chưa có bản mới (kênh cảnh báo chờ Q-23; hiện chỉ có exit code và `/var/log/pps-backup.log`). R2: bản tải lên không tự xóa; đặt quy tắc vòng đời cho bucket (ví dụ xóa sau 35 ngày) trong Cloudflare.

Khôi phục (dừng backend trước, tạo lại database trống như mục Quay lại bản trước):

```bash
docker compose stop backend web
docker compose exec -T db sh -c 'dropdb -U pps --force pps && createdb -U pps pps'
age -d -i key.txt pps-....dump.age | docker compose exec -T db pg_restore -U pps -d pps --no-owner --exit-on-error
docker compose up -d
```

Script này chỉ sao lưu database. Ảnh, audio, video và ghi âm trong MinIO **chưa có bản sao lưu nào**.

Thử khôi phục hằng tháng: đưa tạm `key.txt` lên máy, chạy `BACKUP_AGE_IDENTITY=/path/key.txt ops/backup/restore-test.sh` (dựng PostgreSQL 17 tạm, nạp bản mới nhất, in số bản ghi các bảng chính, xóa container), rồi xóa `key.txt`.

Tự kiểm: `ops/backup/test.sh` (cần age, docker); CI chạy ở `.github/workflows/backup-ci.yml`.
