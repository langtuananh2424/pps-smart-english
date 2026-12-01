#!/usr/bin/env bash
# Trả mã 1 nếu chưa có bản sao lưu thành công trong BACKUP_MAX_AGE_HOURS (mặc định 26 giờ).
# Kênh cảnh báo chờ Q-23: hiện chỉ có exit code + log. BACKUP_NOW (epoch) để giả mốc thời gian khi thử.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
. "$here/common.sh"

[ -f "$STAMP_FILE" ] || die "chưa có bản sao lưu nào"
last="$(cat "$STAMP_FILE")"
now="${BACKUP_NOW:-$(date -u +%s)}"
age=$(( now - last ))
[ "$age" -ge -3600 ] || die "mốc thời gian ở tương lai ($((-age/60)) phút), nghi sai đồng hồ"
if [ "$age" -gt $(( BACKUP_MAX_AGE_HOURS * 3600 )) ]; then
  die "bản gần nhất cách đây $((age/3600)) giờ (> $BACKUP_MAX_AGE_HOURS)"
fi
log "OK: bản gần nhất cách đây $((age/3600)) giờ"
