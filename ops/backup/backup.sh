#!/usr/bin/env bash
# Sao lưu CSDL hằng đêm: pg_dump -Fc -> age (khóa công khai) -> thư mục local [-> R2].
# Dump được mã hóa ngay trên đường ống nên không bao giờ có file chưa mã hóa trên đĩa.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
. "$here/common.sh"

[ -n "${BACKUP_AGE_RECIPIENT:-}" ] || die "thiếu BACKUP_AGE_RECIPIENT, không sao lưu"
umask 077 # trước mkdir/.lock để thư mục và lock không mở quyền
mkdir -p "$BACKUP_DIR"

# Không chạy chồng: lần chạy sau thoát nếu lần trước chưa xong
exec 9>"$BACKUP_DIR/.lock"
flock -n 9 || die "đang có một lần sao lưu khác chạy"

# Chạy dump trong container db qua tiền tố BACKUP_DB_EXEC.
# timeout chạy cả trong container: timeout ngoài chỉ giết client exec, pg_dump trong container sẽ còn chạy.
# BACKUP_DUMP_CMD thay cả lệnh khi thử nghiệm và BỎ QUA timeout trong container.
db_exec="${BACKUP_DB_EXEC:-docker compose --project-directory $COMPOSE_DIR exec -T db}"
dump_cmd="${BACKUP_DUMP_CMD:-$db_exec timeout $BACKUP_TIMEOUT sh -c 'exec pg_dump -U \"\$POSTGRES_USER\" -Fc \"\$POSTGRES_DB\"'}"

name="pps-$(date -u +%Y%m%d-%H%M%S).dump.age"
tmp="$BACKUP_DIR/.$name.part"
cnt="$tmp.n"
trap 'rm -f "$tmp" "$cnt"' EXIT

log "bắt đầu $name"
# Đếm byte dump trước khi mã hóa: age luôn ghi header nên file .age không chứng minh dump có dữ liệu
timeout -k 5 "$BACKUP_TIMEOUT" bash -c "$dump_cmd" | tee >(wc -c > "$cnt") | age -r "$BACKUP_AGE_RECIPIENT" -o "$tmp"
for _ in $(seq 1 50); do [ -s "$cnt" ] && break; sleep 0.1; done
[ "$(cat "$cnt" 2>/dev/null || echo 0)" -gt 0 ] || die "dump rỗng, không giữ bản sao lưu"
[ -s "$tmp" ] || die "file sao lưu rỗng"
mv "$tmp" "$BACKUP_DIR/$name"
date -u +%s > "$STAMP_FILE"
log "xong $name ($(stat -c %s "$BACKUP_DIR/$name") byte)"

"$here/prune.sh"

# R2 chỉ khi bật; khóa API chỉ ghi. Lỗi R2 không làm mất bản local nhưng trả mã lỗi để thấy trong log
if [ "$BACKUP_R2_ENABLED" = "true" ]; then
  : "${BACKUP_R2_BUCKET:?}" "${BACKUP_R2_ENDPOINT:?}" "${BACKUP_R2_ACCESS_KEY_ID:?}" "${BACKUP_R2_SECRET_ACCESS_KEY:?}"
  AWS_ACCESS_KEY_ID="$BACKUP_R2_ACCESS_KEY_ID" AWS_SECRET_ACCESS_KEY="$BACKUP_R2_SECRET_ACCESS_KEY" AWS_DEFAULT_REGION=auto \
    timeout 900 aws s3 cp "$BACKUP_DIR/$name" "s3://$BACKUP_R2_BUCKET/$name" --endpoint-url "$BACKUP_R2_ENDPOINT" --only-show-errors \
    || { log "ERROR: tải lên R2 thất bại" >&2; exit 2; }
  log "đã tải lên R2"
fi
