#!/usr/bin/env bash
# Thử khôi phục hằng tháng: giải mã bản mới nhất, nạp vào PostgreSQL 17 tạm (container dùng một lần),
# đếm bản ghi vài bảng chính rồi xóa container. Cần khóa riêng age: BACKUP_AGE_IDENTITY=<file>
# (khóa riêng không nằm trên server; đưa tạm vào khi thử rồi xóa).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
. "$here/common.sh"

[ -f "${BACKUP_AGE_IDENTITY:-}" ] || die "đặt BACKUP_AGE_IDENTITY trỏ tới khóa riêng age"
tables="${BACKUP_COUNT_TABLES:-users courses orders lessons classes}"
latest="$(ls "$BACKUP_DIR" | { grep -E '^pps-[0-9]{8}-[0-9]{6}\.dump\.age$' || true; } | sort | tail -n1)"
[ -n "$latest" ] || die "không có bản sao lưu để thử"

cname="pps-restore-test-$$"
trap 'docker rm -f "$cname" >/dev/null 2>&1 || true' EXIT
# Không công bố cổng, chỉ dùng qua docker exec nên trust auth: không đưa mật khẩu lên dòng lệnh
docker run -d --name "$cname" --memory 1g -e POSTGRES_HOST_AUTH_METHOD=trust postgres:17-alpine >/dev/null
# Hỏi qua TCP: server tạm lúc init chỉ nghe socket, nên chỉ server thật mới trả lời
for _ in $(seq 1 60); do docker exec "$cname" pg_isready -h 127.0.0.1 -U postgres -q && break; sleep 1; done
docker exec "$cname" pg_isready -h 127.0.0.1 -U postgres -q || die "PostgreSQL tạm không lên"

log "khôi phục $latest"
timeout "$BACKUP_TIMEOUT" age -d -i "$BACKUP_AGE_IDENTITY" "$BACKUP_DIR/$latest" \
  | docker exec -i "$cname" timeout "$BACKUP_TIMEOUT" pg_restore -U postgres -d postgres --no-owner --exit-on-error
for t in $tables; do
  echo "$t: $(docker exec "$cname" timeout "$BACKUP_TIMEOUT" psql -U postgres -Atc "select count(*) from $t")"
done
log "thử khôi phục xong, container tạm sẽ bị xóa"
