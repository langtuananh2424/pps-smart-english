#!/usr/bin/env bash
# Giữ N bản hằng ngày (bản mới nhất của mỗi ngày, N ngày gần nhất)
# + M bản hằng tuần (bản mới nhất của mỗi tuần ISO, M tuần gần nhất). Còn lại xóa.
# Dựa vào tên file (pps-YYYYmmdd-HHMMSS.dump.age) nên không phụ thuộc mtime.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
. "$here/common.sh"

list() { ls "$BACKUP_DIR" | { grep -E '^pps-[0-9]{8}-[0-9]{6}\.dump\.age$' || true; }; }

keep=$(list | sort -r | {
  daily=0; weekly=0; last_day=""; last_week=""
  while read -r f; do
    day="${f:4:8}"; week="$(date -d "$day" +%G-%V)"; k=0
    if [ "$day" != "$last_day" ] && [ "$daily" -lt "$BACKUP_KEEP_DAILY" ]; then k=1; daily=$((daily+1)); fi
    if [ "$week" != "$last_week" ] && [ "$weekly" -lt "$BACKUP_KEEP_WEEKLY" ]; then k=1; weekly=$((weekly+1)); fi
    last_day="$day"; last_week="$week"
    if [ $k -eq 1 ]; then echo "$f"; fi
  done
})
# .part mồ côi (tiến trình bị KILL) cũ hơn 1 ngày; file đang ghi thì mới nên không đụng
find "$BACKUP_DIR" -maxdepth 1 -name '.pps-*.dump.age.part*' -mtime +0 -delete

list | while read -r f; do
  echo "$keep" | grep -qxF "$f" || { rm -f "$BACKUP_DIR/$f"; log "xóa bản cũ $f"; }
done
