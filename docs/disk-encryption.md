# Mã hóa dữ liệu PostgreSQL và MinIO bằng LUKS

Dùng LUKS2 cho riêng dữ liệu PPS Smart English trên server Linux dùng chung (NFR-SEC-08, D-250). Chuẩn bị một phân vùng trống đã cấp riêng hoặc một file riêng đủ dung lượng. Dùng cửa sổ bảo trì và quyền quản trị đã cấp.

## Dựng mới (chưa có dữ liệu)

Làm trước lần deploy đầu của production thì không phải chuyển dữ liệu. Tạo vùng mã hóa theo mục "Tạo vùng mã hóa riêng" bên dưới, rồi:

```bash
M=/mnt/pps-smart-english-data
findmnt --mountpoint "$M"          # phải ra /dev/mapper/pps-smart-english-data, không thì dừng
sudo mkdir -p "$M"/{db,redis,media,production}
sudo chown <user chạy runner> "$M/production"
sudo ln -s "$M/production" /opt/pps-smart-english/production   # thư mục production phải chưa tồn tại
sudo cp ops/deploy/docker-compose.encrypted.yml "$M/production/docker-compose.override.yml"
```

Thêm `DATA_DIR=/mnt/pps-smart-english-data` vào `.env`. Cả thư mục production nằm trong vùng mã hóa vì `.env` chứa mật khẩu và
`backups/` chứa bản dump chưa mã hóa mà `deploy.sh` tạo trước mỗi lần deploy.

Sau khi máy chủ khởi động lại, ổ còn khóa nên container không lên và deploy báo lỗi. Mở khóa, mount, rồi `sudo docker compose up -d` trong thư mục production.

## Chuẩn bị và thử khôi phục

1. Xác nhận Docker context và tên project PPS Smart English. Từ thư mục triển khai, dùng đúng lệnh Compose của project đó để lấy ID container `db`, `minio`. Dùng `docker inspect --format '{{range .Mounts}}{{println .Source .Destination}}{{end}}' <container>` để ghi lại nguồn dữ liệu đang dùng và đích trong container. Lưu cấu hình Compose và thông tin mount để quay lui.
2. Kiểm tra dung lượng dữ liệu và chỗ trống bằng `du -sh`, `df -h` và `findmnt -T` trên từng đường dẫn. Chừa dung lượng cho dữ liệu tăng thêm, bản sao và công việc trên máy dùng chung.
3. Tạo bản sao PostgreSQL mới bằng `ops/backup/backup.sh` với `COMPOSE_DIR` hoặc `BACKUP_DB_EXEC` trỏ đúng project và `BACKUP_AGE_RECIPIENT` đã xác nhận. Sao lưu riêng dữ liệu MinIO vào nơi lưu trữ đã mã hóa, có bản ngoài máy. Nếu sao lưu ở mức file, dừng luồng ghi và MinIO trước khi chụp bản sao nhất quán. Chạy `ops/backup/check.sh` để kiểm tra bản PostgreSQL mới.
4. Trên máy thử có vùng dữ liệu Docker đã mã hóa, đặt `BACKUP_DIR` tới thư mục chứa bản cần thử, `BACKUP_AGE_IDENTITY` tới file khóa riêng cấp tạm, rồi chạy `bash ops/backup/restore-test.sh`. Script giải mã qua luồng vào PostgreSQL 17 tạm, chạy `pg_restore --exit-on-error` và đếm bản ghi. Đối chiếu số đếm với số liệu đã ghi cùng bản sao, ghi thời gian phục hồi, rồi thu hồi khóa tạm và dọn cả dữ liệu Docker của lần thử. Thử riêng việc khôi phục MinIO vào kho thử đã mã hóa và đối chiếu danh sách đối tượng, dung lượng và checksum đã lưu.

## Tạo vùng mã hóa riêng

- **Phân vùng:** đặt `TARGET` là đường dẫn ổn định như `/dev/disk/by-id/<phân-vùng-đã-cấp>`. Đối chiếu ID, kích thước, loại và thiết bị cha bằng `lsblk -p -o NAME,TYPE,SIZE,FSTYPE,MOUNTPOINTS,MODEL,SERIAL`. Dùng `findmnt`, `swapon --show` và `sudo wipefs --no-act "$TARGET"` để kiểm tra. Dừng nếu có dữ liệu, mount, swap, thành viên RAID/LVM hoặc tên thiết bị không khớp.
- **File:** trong thư mục riêng của PPS Smart English, kiểm tra đường dẫn tuyệt đối, dung lượng hệ thống file và file đích chưa tồn tại. Tạo file mới với quyền `0600` và cấp phát đủ dung lượng (ví dụ `fallocate -l "$SIZE" "$TARGET"`), trong đó `SIZE` là dung lượng đã duyệt. Xác nhận bằng `stat` và `du -h`. Gắn file với `sudo losetup --find --show "$TARGET"`, kiểm tra đầu ra của `sudo losetup -l` khớp đúng file rồi dùng thiết bị loop đó làm `TARGET` cho các lệnh bên dưới.

**Cảnh báo:** `luksFormat` có thể làm dữ liệu trên đích mất khả năng truy cập. Chỉ chạy sau khi kiểm tra đúng đích trống và bản sao đã phục hồi được.

```bash
sudo cryptsetup luksFormat --type luks2 "$TARGET"
sudo cryptsetup open "$TARGET" pps-smart-english-data
sudo cryptsetup status pps-smart-english-data
sudo wipefs --no-act /dev/mapper/pps-smart-english-data
```

**Cảnh báo:** `mkfs.ext4` ghi đè cấu trúc hệ thống file. Chỉ chạy một lần trên thiết bị mapper mới, sau khi `cryptsetup status` khớp với đích đã duyệt và `wipefs` xác nhận mapper trống.

```bash
sudo mkfs.ext4 /dev/mapper/pps-smart-english-data
sudo install -d -m 0750 /mnt/pps-smart-english-data
sudo mount /dev/mapper/pps-smart-english-data /mnt/pps-smart-english-data
findmnt --mountpoint /mnt/pps-smart-english-data
```

Lưu mật khẩu LUKS trong kho bí mật của công ty, có quyền truy cập cho người trực được phân công và bản dự phòng bảo mật ngoài máy. Dùng `cryptsetup luksHeaderBackup` lưu header ở nơi hạn chế quyền truy cập ngoài máy. Giữ khóa riêng `age` ngoài server, tách khỏi bản sao PostgreSQL. Tránh đưa khóa vào repo, dòng lệnh, lịch sử shell hoặc cùng ổ dữ liệu. [cryptsetup luksFormat](https://man7.org/linux/man-pages/man8/cryptsetup-luksFormat.8.html), [cryptsetup luksHeaderBackup](https://man7.org/linux/man-pages/man8/cryptsetup-luksHeaderBackup.8.html)

## Chuyển dữ liệu và kiểm tra

1. Chặn ghi từ web, backend, worker và tác vụ của đúng project. Dừng PostgreSQL và MinIO sạch bằng Compose, xác nhận các container đã dừng và không còn tiến trình ghi. Kiểm tra lại bản sao đã mã hóa và xác nhận mount trỏ tới mapper PPS Smart English.
2. Chép toàn bộ thư mục dữ liệu PostgreSQL và MinIO, kể cả file ẩn và metadata, sang hai thư mục `db/` và `media/` bên trong mount. Dùng `rsync -aHAX --numeric-ids "$SRC/" "$DST/"` cho từng thư mục với đường dẫn đã đối chiếu từ bước chuẩn bị. Kiểm tra lại quyền/UID/GID, dung lượng và kết quả `rsync -aHAXn --checksum --numeric-ids "$SRC/" "$DST/"`.
3. Trong cấu hình triển khai, thay nguồn hai mount bằng bind mount vào các thư mục mới. Giữ đích PostgreSQL là `/var/lib/postgresql/data`, đích MinIO là `/data`. Dùng bind mount dạng dài với `bind.create_host_path: false`, chỉ tạo `db/` và `media/` khi mount đã lên. Với quy trình mở khóa thủ công, đặt `restart: "no"` cho dịch vụ của project cần chờ mount và khởi động project thủ công sau khi xác nhận mount.
4. Giữ chế độ bảo trì, kiểm tra cấu hình Compose đã hợp nhất, khởi động project và kiểm tra lại mount thực tế của cả hai container. Xác nhận PostgreSQL sẵn sàng và số đếm đúng, đọc thử đối tượng MinIO đã biết, kiểm tra luồng đọc và ghi thử đã được duyệt, rồi mở lại lưu lượng. Bật lại lịch sao lưu và kiểm tra bản sao sau chuyển đổi.

## Mở khóa sau khi khởi động lại

Xác nhận đúng phân vùng hoặc gắn lại đúng file vào một loop device qua `losetup`. Chạy `sudo cryptsetup open "$TARGET" pps-smart-english-data`, nhập mật khẩu qua lời nhắc, rồi mount mapper như trên. Dùng `findmnt --mountpoint` và `cryptsetup status` xác nhận đúng nguồn, kiểm tra hai thư mục dữ liệu rồi mới chạy Compose. Thử quy trình này trong cửa sổ bảo trì. Khi cần khóa lại, xác nhận project đã dừng, unmount, chạy `cryptsetup close pps-smart-english-data`, rồi chỉ tháo loop device đã đối chiếu nếu dùng file.

## Quay lui

Dừng ghi và dừng project trước khi đổi mount. Nếu chưa nhận ghi mới, khôi phục cấu hình cũ và kiểm tra các mount, dữ liệu và health trước khi mở lưu lượng. Nếu đã nhận ghi mới, tạo bản sao mã hóa mới của trạng thái hiện tại và phục hồi có kiểm chứng sang đích quay lui đã duyệt. Chỉ mở lại khi xác nhận các ghi từ lúc chuyển đổi đã có ở đích. Giữ nguồn cũ hạn chế truy cập trong thời gian quay lui và xử lý theo quy trình xóa dữ liệu của công ty sau khi kết thúc.
