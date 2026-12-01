#!/usr/bin/env bash
# Tự kiểm bộ sao lưu: cần bash, age, docker, flock, GNU date/coreutils. Chạy: ops/backup/test.sh
# Phần tích hợp dựng một PostgreSQL 17 tạm có dữ liệu mẫu và tự dọn.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
export BACKUP_ENV_FILE=/nonexistent
work="$(mktemp -d)"; db="pps-backup-test-db-$$"
trap 'docker rm -f "$db" >/dev/null 2>&1 || true; rm -rf "$work"' EXIT
fail=0
ok()   { echo "PASS $1"; }
ko()   { echo "FAIL $1"; fail=1; }
check() { local n="$1"; shift; if "$@"; then ok "$n"; else ko "$n"; fi; }

age-keygen -o "$work/key.txt" 2>"$work/pub.txt"; export BACKUP_AGE_RECIPIENT="$(awk '/Public key/{print $3}' "$work/pub.txt")"
export BACKUP_DIR="$work/bk"; export BACKUP_AGE_IDENTITY="$work/key.txt"

# 1. thiếu recipient: dừng lỗi, không để lại file
mkdir -p "$BACKUP_DIR"
( unset BACKUP_AGE_RECIPIENT; BACKUP_DUMP_CMD='echo secret' "$here/backup.sh" ) >/dev/null 2>&1 && ko "thiếu recipient phải lỗi" || ok "thiếu recipient: lỗi"
check "thiếu recipient: không có file" test -z "$(ls -A "$BACKUP_DIR")"

# 2. dựng PG17 tạm có dữ liệu mẫu
docker run -d --name "$db" -e POSTGRES_USER=pps -e POSTGRES_DB=pps -e POSTGRES_PASSWORD=x postgres:17-alpine >/dev/null
for _ in $(seq 1 60); do docker exec "$db" pg_isready -U pps -q && break; sleep 1; done; sleep 3
docker exec "$db" psql -U pps -qc "create table users(id serial primary key,e text); insert into users(e) select 'u'||g from generate_series(1,42) g; create table courses(id serial primary key); insert into courses select from generate_series(1,7); create table orders(id int); create table lessons(id int); create table classes(id int);"
export BACKUP_DUMP_CMD="docker exec -i $db pg_dump -U pps -Fc pps"

# 3. backup thật: có file .age, không có file thô, R2 tắt không gọi mạng (aws giả ghi dấu nếu bị gọi)
mkdir -p "$work/bin"; printf '#!/bin/sh\necho called >> "%s/aws.log"\n' "$work" > "$work/bin/aws"; chmod +x "$work/bin/aws"
PATH="$work/bin:$PATH" "$here/backup.sh" >/dev/null
check "có đúng 1 file .age" test "$(ls "$BACKUP_DIR" | grep -c '\.dump\.age$')" = 1
check "không có file chưa mã hóa" test -z "$(ls -A "$BACKUP_DIR" | grep -v -e '\.age$' -e '^last_success$' -e '^\.lock$' || true)"
check "R2 tắt: không gọi aws" test ! -e "$work/aws.log"
f="$(ls "$BACKUP_DIR"/pps-*.age)"
check "file đã mã hóa (không đọc được PGDMP)" test -z "$(head -c5 "$f" | grep PGDMP || true)"

# 4. R2 bật: gọi aws; thiếu biến thì lỗi
BACKUP_R2_ENABLED=true BACKUP_R2_BUCKET=b BACKUP_R2_ENDPOINT=http://x BACKUP_R2_ACCESS_KEY_ID=a BACKUP_R2_SECRET_ACCESS_KEY=s PATH="$work/bin:$PATH" "$here/backup.sh" >/dev/null
check "R2 bật: gọi aws" test -e "$work/aws.log"
rm -f "$BACKUP_DIR"/pps-*.age; sleep 1; "$here/backup.sh" >/dev/null

# 5. thử khôi phục: số bản ghi khớp
out="$("$here/restore-test.sh")"; echo "$out"
check "khôi phục: users=42" grep -qx 'users: 42' <<<"$out"
check "khôi phục: courses=7" grep -qx 'courses: 7' <<<"$out"
check "container tạm đã xóa" test -z "$(docker ps -aq -f name=pps-restore-test)"

# 6. kiểm tra 26 giờ
now=$(date -u +%s)
echo $((now-3600)) > "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null && ok "check: bản mới -> 0" || ko "check: bản mới"
echo $((now-27*3600)) > "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null 2>&1 && ko "check: quá hạn phải lỗi" || ok "check: quá hạn -> lỗi"
echo $((now-1000)) > "$BACKUP_DIR/last_success"; BACKUP_NOW=$((now+27*3600)) "$here/check.sh" >/dev/null 2>&1 && ko "check: giả mốc" || ok "check: giả mốc BACKUP_NOW -> lỗi"
rm "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null 2>&1 && ko "check: chưa có stamp" || ok "check: chưa có stamp -> lỗi"

# 7. giữ 7 ngày + 4 tuần bằng file giả (120 ngày, 2 bản/ngày)
rm -f "$BACKUP_DIR"/pps-*.age
for i in $(seq 0 119); do d=$(date -u -d "2026-11-30 -$i day" +%Y%m%d); : > "$BACKUP_DIR/pps-$d-010000.dump.age"; : > "$BACKUP_DIR/pps-$d-020000.dump.age"; done
"$here/prune.sh" >/dev/null
left="$(ls "$BACKUP_DIR" | grep -c '\.dump\.age$')"; echo "còn lại $left file"
check "7 ngày gần nhất giữ, mỗi ngày bản mới nhất" bash -c "for i in 0 1 2 3 4 5 6; do d=\$(date -u -d '2026-11-30 -'\$i' day' +%Y%m%d); test -e '$BACKUP_DIR'/pps-\$d-020000.dump.age || exit 1; test ! -e '$BACKUP_DIR'/pps-\$d-010000.dump.age || exit 1; done"
check "tổng 7 + tối đa 4 tuần (<= 11, >= 8)" test "$left" -le 11 -a "$left" -ge 8
check "bản 100 ngày trước đã xóa" test ! -e "$BACKUP_DIR/pps-$(date -u -d '2026-11-30 -100 day' +%Y%m%d)-020000.dump.age"

# ---- Bổ sung (tester, #36): lỗi giữa chừng, timeout, lock, bí mật, quyền file, prune biên, check, cron ----
reset() { rm -rf "$BACKUP_DIR"; mkdir -p "$BACKUP_DIR"; }
# chỉ còn file .age đã mã hóa và file hệ thống; không .part, không file thô
clean_dir() { test -z "$(ls -A "$BACKUP_DIR" | grep -v -e '^last_success$' -e '^\.lock$' || true)"; }

# 8. dump lỗi giữa chừng (pg_dump chết sau khi đã nhả dữ liệu): không giữ file, không ghi mốc
reset
BACKUP_DUMP_CMD='head -c 4096 /dev/urandom; exit 3' "$here/backup.sh" >/dev/null 2>&1 && ko "dump lỗi phải trả lỗi" || ok "dump lỗi: trả lỗi"
check "dump lỗi: không còn file nào" clean_dir
check "dump lỗi: không ghi last_success" test ! -e "$BACKUP_DIR/last_success"

# 9. age lỗi giữa chừng / đĩa đầy giả: age ghi dở rồi thoát 1
mkdir -p "$work/fakeage"
cat > "$work/fakeage/age" <<'EOF'
#!/usr/bin/env bash
while [ $# -gt 0 ]; do [ "$1" = -o ] && out="$2"; shift; done
head -c 100 > "$out"; echo "age: write: no space left on device" >&2; exit 1
EOF
chmod +x "$work/fakeage/age"
reset
PATH="$work/fakeage:$PATH" BACKUP_DUMP_CMD='head -c 100000 /dev/zero' "$here/backup.sh" >/dev/null 2>&1 && ko "age lỗi phải trả lỗi" || ok "age lỗi: trả lỗi"
check "age lỗi / đĩa đầy: không để lại .part hay file sao lưu" clean_dir

# 10. dump rỗng nhưng exit 0 (pg_dump không nhả gì): không được coi là thành công
reset
BACKUP_DUMP_CMD='true' "$here/backup.sh" >/dev/null 2>&1 && ko "dump rỗng phải trả lỗi" || ok "dump rỗng: trả lỗi"
check "dump rỗng: không ghi last_success" test ! -e "$BACKUP_DIR/last_success"

# 11. timeout cắt tiến trình treo trên máy (kể cả tiến trình con)
reset; t0=$(date +%s)
BACKUP_TIMEOUT=2 BACKUP_DUMP_CMD='echo x; sleep 31' "$here/backup.sh" >/dev/null 2>&1 && ko "timeout phải trả lỗi" || ok "timeout: trả lỗi"
check "timeout: dừng trong 10 giây" test $(( $(date +%s) - t0 )) -lt 10
check "timeout: không còn tiến trình sleep 31" bash -c '! pgrep -f "[s]leep 31" >/dev/null'
check "timeout: không còn file" clean_dir

# 12. timeout cắt cả tiến trình chạy trong container db (BACKUP_DB_EXEC dùng chung đường bọc timeout với bản thật)
docker exec "$db" sh -c 'mkdir -p /usr/local/sbin; printf "#!/bin/sh\nexec sleep 37\n" > /usr/local/sbin/pg_dump; chmod +x /usr/local/sbin/pg_dump'
reset
env -u BACKUP_DUMP_CMD BACKUP_TIMEOUT=2 BACKUP_DB_EXEC="docker exec -i $db" "$here/backup.sh" >/dev/null 2>&1 && ko "timeout container phải trả lỗi" || ok "timeout container: trả lỗi"
sleep 1
check "timeout: tiến trình trong container db cũng bị dừng" bash -c "! docker exec $db pgrep -f '[s]leep 37' >/dev/null"
check "timeout container: không file, không last_success" clean_dir
docker exec "$db" sh -c 'pkill -f "[s]leep 37"; rm -f /usr/local/sbin/pg_dump' >/dev/null 2>&1 || true

# 13. bị kill (TERM từ ngoài) giữa chừng: dọn .part; bị KILL: .part còn lại nhưng đã mã hóa
reset
BACKUP_DUMP_CMD='head -c 50000 /dev/urandom; sleep 30' "$here/backup.sh" >/dev/null 2>&1 & bp=$!
sleep 1; kill -TERM "$bp"; wait "$bp" 2>/dev/null || true; pkill -f 'sleep 30' 2>/dev/null || true; sleep 1
check "kill TERM: không để lại .part" clean_dir
reset
BACKUP_DUMP_CMD='printf "PGDMP-plaintext"; head -c 50000 /dev/urandom; sleep 30' "$here/backup.sh" >/dev/null 2>&1 & bp=$!
sleep 1; kill -KILL "$bp"; wait "$bp" 2>/dev/null || true; pkill -f 'sleep 30' 2>/dev/null || true; sleep 1
check "kill -9: phần còn lại (nếu có) đã mã hóa, không có PGDMP" bash -c 'for f in "$0"/.* "$0"/*; do [ -f "$f" ] || continue; ! grep -q PGDMP "$f" || exit 1; done' "$BACKUP_DIR"

# 14. flock: lần chạy thứ hai thoát ngay, lần đầu vẫn xong, chỉ một file
reset
BACKUP_DUMP_CMD='sleep 3; echo data' "$here/backup.sh" >/dev/null 2>&1 & bp=$!
sleep 1; t0=$(date +%s)
out2="$(BACKUP_DUMP_CMD='echo other' "$here/backup.sh" 2>&1)" && ko "chạy chồng phải bị chặn" || ok "chạy chồng: lần hai bị chặn"
check "chạy chồng: lần hai thoát ngay" test $(( $(date +%s) - t0 )) -lt 2
check "chạy chồng: có thông báo lock" grep -q "đang có một lần sao lưu khác" <<<"$out2"
wait "$bp"; check "chạy chồng: lần đầu xong, đúng 1 file" test "$(ls "$BACKUP_DIR" | grep -c '\.dump\.age$')" = 1

# 15. bí mật không ra log hay dòng lệnh
mkdir -p "$work/spy"
printf '#!/bin/sh\nps -eo args > "%s/ps.txt"; echo called >> "%s/aws.log"\n' "$work" "$work" > "$work/spy/aws"; chmod +x "$work/spy/aws"
reset
log15="$(BACKUP_R2_ENABLED=true BACKUP_R2_BUCKET=b BACKUP_R2_ENDPOINT=http://x BACKUP_R2_ACCESS_KEY_ID=AKIDTEST BACKUP_R2_SECRET_ACCESS_KEY=SuperSecret123 PATH="$work/spy:$PATH" BACKUP_DUMP_CMD='echo d' "$here/backup.sh" 2>&1)"
check "R2: khóa bí mật không có trong log" bash -c '! grep -q SuperSecret123 <<<"$0"' "$log15"
check "R2: khóa bí mật không có trên dòng lệnh (ps)" bash -c '! grep -q SuperSecret123 "$0"' "$work/ps.txt"
# restore-test: mật khẩu PG tạm không được nằm trên dòng lệnh docker (ps, docker inspect thấy)
printf '#!/bin/sh\necho "$*" >> "%s/docker-args.log"\nexec %s "$@"\n' "$work" "$(command -v docker)" > "$work/spy/docker"; chmod +x "$work/spy/docker"
BACKUP_DUMP_CMD="docker exec -i $db pg_dump -U pps -Fc pps" "$here/backup.sh" >/dev/null
PATH="$work/spy:$PATH" BACKUP_COUNT_TABLES=users "$here/restore-test.sh" >/dev/null 2>&1 || true
check "restore-test: không truyền POSTGRES_PASSWORD=<giá trị> trên dòng lệnh" bash -c '! grep -qE "POSTGRES_PASSWORD=[0-9a-f]{8,}" "$0"' "$work/docker-args.log"
check "restore-test: không lộ khóa riêng age ra dòng lệnh" bash -c '! grep -q AGE-SECRET-KEY "$0"' "$work/docker-args.log"

# 16. quyền file chặt
check "quyền: file sao lưu 600" test "$(stat -c %a "$(ls "$BACKUP_DIR"/pps-*.age | head -n1)")" = 600
check "quyền: last_success 600" test "$(stat -c %a "$BACKUP_DIR/last_success")" = 600

# 17. prune biên
reset; "$here/prune.sh" >/dev/null; check "prune: thư mục rỗng không lỗi" test $? = 0
reset
for n in notes.txt pps-20200101-000000.dump.age.bak .pps-20200101-000000.dump.age.part pps-2020011-000000.dump.age PPS-20200101-000000.dump.age pps-20200101-000000.dump; do : > "$BACKUP_DIR/$n"; done
for i in $(seq 0 59); do : > "$BACKUP_DIR/pps-$(date -u -d "2026-11-30 -$i day" +%Y%m%d)-010000.dump.age"; done
"$here/prune.sh" >/dev/null
check "prune: tên file lạ không bị xóa" bash -c 'for n in notes.txt pps-20200101-000000.dump.age.bak .pps-20200101-000000.dump.age.part pps-2020011-000000.dump.age PPS-20200101-000000.dump.age pps-20200101-000000.dump; do test -e "$0/$n" || exit 1; done' "$BACKUP_DIR"
# đổi năm + tuần ISO 53: 2026-12-28..2027-01-03 là 2026-W53
reset
for d in 20261207 20261214 20261221 20261227 20261228 20261229 20261231 20270101 20270102 20270103 20270104 20270105 20270106 20270107 20270108 20270109 20270110; do : > "$BACKUP_DIR/pps-$d-020000.dump.age"; done
"$here/prune.sh" >/dev/null
keep17="$(ls "$BACKUP_DIR" | sed -E 's/pps-([0-9]{8}).*/\1/' | tr '\n' ' ')"; echo "đổi năm, còn: $keep17"
# 7 ngày gần nhất: 0104..0110 (2027-W01); tuần: W01(0110) W53(0103) W52(1227) W51(1214)
check "đổi năm: giữ 7 ngày 0104..0110" bash -c 'for d in 20270104 20270105 20270106 20270107 20270108 20270109 20270110; do test -e "$0/pps-$d-020000.dump.age" || exit 1; done' "$BACKUP_DIR"
check "đổi năm: bản tuần 2026-W53 là 20270103" test -e "$BACKUP_DIR/pps-20270103-020000.dump.age"
check "đổi năm: 20270101 (cũng W53, không mới nhất) bị xóa" test ! -e "$BACKUP_DIR/pps-20270101-020000.dump.age"
check "đổi năm: bản tuần 2026-W52 là 20261227" test -e "$BACKUP_DIR/pps-20261227-020000.dump.age"
check "đổi năm: 20261221 (cùng W52, cũ hơn) bị xóa" test ! -e "$BACKUP_DIR/pps-20261221-020000.dump.age"
check "đổi năm: bản tuần 2026-W51 là 20261214" test -e "$BACKUP_DIR/pps-20261214-020000.dump.age"
check "đổi năm: 20261207 (tuần thứ 5) bị xóa" test ! -e "$BACKUP_DIR/pps-20261207-020000.dump.age"
# tên khớp mẫu nhưng ngày không hợp lệ: không làm prune chết, không xóa bản hợp lệ gần nhất
reset; : > "$BACKUP_DIR/pps-20261399-000000.dump.age"; : > "$BACKUP_DIR/pps-20261130-010000.dump.age"
"$here/prune.sh" >/dev/null 2>&1; check "prune: ngày không hợp lệ không làm lỗi" test $? = 0
check "prune: bản hợp lệ mới nhất vẫn giữ" test -e "$BACKUP_DIR/pps-20261130-010000.dump.age"

# 18. check.sh thêm
now=$(date -u +%s)
echo $((now-26*3600+60)) > "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null && ok "check: 25h59 -> 0" || ko "check: 25h59"
echo garbage > "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null 2>&1 && ko "check: mốc hỏng phải lỗi" || ok "check: mốc hỏng -> lỗi"
: > "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null 2>&1 && ko "check: mốc rỗng phải lỗi" || ok "check: mốc rỗng -> lỗi"
# mốc là biểu thức: không được thực thi lệnh (arithmetic injection)
echo 'a[$(touch '"$work"'/pwned)]' > "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null 2>&1 || true
check "check: nội dung mốc không được thực thi" test ! -e "$work/pwned"

# 19. cron: cú pháp /etc/cron.d (5 trường thời gian + user + lệnh), đường dẫn khớp README, có newline cuối
cron="$here/pps-backup.cron"
check "cron: mọi dòng lệnh có user root và script tồn tại" bash -c 'grep -vE "^\s*(#|$)" "$0" | grep -vE "^[A-Z_]+=" | while read -r m h dom mon dow user cmd _; do [ "$user" = root ] || exit 1; s="$(basename "$cmd")"; [ -x "$1/$s" ] || exit 1; case "$cmd" in /opt/pps-smart-english/ops/backup/*) ;; *) exit 1;; esac; done' "$cron" "$here"
check "cron: kết thúc bằng newline" test "$(tail -c1 "$cron" | od -An -c | tr -d ' ')" = '\n'
check "cron: README nói đúng đường dẫn script" grep -q '/opt/pps-smart-english/ops/backup' "$here/../../README.md"

# 20. umask: thư mục sao lưu và .lock không mở quyền (tạo mới dưới umask 022)
rm -rf "$BACKUP_DIR"
( umask 022; BACKUP_DUMP_CMD='echo d' "$here/backup.sh" >/dev/null 2>&1 )
check "umask: thư mục sao lưu 700" test "$(stat -c %a "$BACKUP_DIR")" = 700
check "umask: .lock 600" test "$(stat -c %a "$BACKUP_DIR/.lock")" = 600

# 21. prune dọn .part mồ côi cũ hơn 1 ngày, giữ .part mới
reset
: > "$BACKUP_DIR/.pps-20200101-000000.dump.age.part"; touch -d '3 days ago' "$BACKUP_DIR/.pps-20200101-000000.dump.age.part"
: > "$BACKUP_DIR/.pps-20200102-000000.dump.age.part"
"$here/prune.sh" >/dev/null
check "prune: .part cũ bị xóa" test ! -e "$BACKUP_DIR/.pps-20200101-000000.dump.age.part"
check "prune: .part mới còn" test -e "$BACKUP_DIR/.pps-20200102-000000.dump.age.part"

# 22. restore-test: timeout bọc cả pg_restore và psql trong container
check "restore-test: pg_restore và psql chạy dưới timeout" bash -c 'grep -q "timeout .*pg_restore" "$0" && grep -q "timeout .*psql" "$0"' "$here/restore-test.sh"

# 23. check.sh: mốc ở tương lai quá 1 giờ -> lỗi, lệch dưới 1 giờ -> OK
echo $((now+2*3600)) > "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null 2>&1 && ko "check: mốc tương lai 2h phải lỗi" || ok "check: mốc tương lai 2h -> lỗi"
echo $((now+600)) > "$BACKUP_DIR/last_success"; "$here/check.sh" >/dev/null 2>&1 && ok "check: lệch đồng hồ 10 phút -> 0" || ko "check: lệch đồng hồ 10 phút"

# 24. cron khai báo PATH đầy đủ
check "cron: khai báo PATH có /usr/local/bin và /bin" grep -qE '^PATH=.*/usr/local/bin.*:/bin$' "$cron"

# 25. restore-test chờ PostgreSQL tạm qua TCP: entrypoint dựng server tạm chỉ nghe socket rồi tắt/khởi động lại,
# pg_isready qua socket báo sẵn sàng đúng lúc server tạm sắp tắt -> chập chờn "PostgreSQL tạm không lên" (~30%)
check "restore-test: mọi pg_isready đều qua TCP (-h 127.0.0.1)" bash -c 'n=$(grep -c "pg_isready" "$0"); [ "$n" -gt 0 ] && [ "$(grep "pg_isready" "$0" | grep -c -- "-h 127.0.0.1")" = "$n" ]' "$here/restore-test.sh"

# 26. restore-test khi chưa có bản nào: báo lỗi rõ ràng, không thoát im lặng
mkdir -p "$work/empty"
out26="$(BACKUP_DIR="$work/empty" "$here/restore-test.sh" 2>&1)" && ko "restore-test rỗng phải lỗi" || ok "restore-test rỗng: trả lỗi"
check "restore-test rỗng: có thông báo 'không có bản sao lưu'" grep -q "không có bản sao lưu" <<<"$out26"

exit $fail
