#!/usr/bin/env bash
# Deploy một môi trường (staging/production) trên máy chủ. Gọi từ job deploy của docker-publish.yml.
# Thư mục môi trường chứa docker-compose.yml (job vừa chép) và .env.
#
#   DEPLOY_PATH=/opt/pps-smart-english/staging TAG=staging-1a2b3c4 ops/deploy/deploy.sh
#
# Thứ tự: pull (thiếu image thì dừng, chưa đụng gì) -> sao lưu DB đang chạy -> up --wait
# -> kiểm tra /actuator/health = UP -> ghi TAG vào .env -> ghi lịch sử -> dọn image cũ.
# TAG trong môi trường shell ghi đè TAG trong .env (luật nội suy của docker compose).
# Deploy healthy thì TAG được ghi vào .env, nên "docker compose up -d" chạy tay (ví dụ sau khi khởi động lại
# máy chủ) dùng đúng image đang có trên máy, không kéo *-latest từ GHCR (root thường chưa đăng nhập GHCR).
set -euo pipefail

: "${DEPLOY_PATH:?thiếu DEPLOY_PATH}"
: "${TAG:?thiếu TAG}"
HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-300}"     # giây chờ mọi service healthy (Flyway chạy trong lúc này)
BACKUP_TIMEOUT="${BACKUP_TIMEOUT:-900}"     # giây cho pg_dump trước deploy
BACKUP_KEEP="${BACKUP_KEEP:-10}"            # số bản sao lưu trước deploy giữ lại
IMAGE_KEEP="${IMAGE_KEEP:-3}"               # số tag cũ mỗi image giữ lại trên máy để rollback nhanh
WEB_TIMEOUT="${WEB_TIMEOUT:-60}"            # giây chờ nginx của web trả trang chủ (web không có healthcheck nên up --wait không chờ)

log() { echo "$(date -u +%FT%TZ) deploy: $*"; }
die() { log "ERROR: $*" >&2; exit 1; }

# TAG đi vào tên file và tham chiếu image nên chỉ nhận dạng tag do workflow tạo.
[[ "$TAG" =~ ^(staging|prod)-[0-9a-f]{7,40}$ ]] || die "TAG không hợp lệ: $TAG (cần staging-<sha> hoặc prod-<sha>)"
export TAG

cd "$DEPLOY_PATH"
[ -f docker-compose.yml ] || die "không có docker-compose.yml trong $DEPLOY_PATH"
dc() { docker compose "$@"; }

# Production không được chạy bằng giá trị mẫu, cổng giả hay .env chép từ staging. Chỉ in tên biến, không in giá trị.
check_prod_env() {
  local conf bad
  conf="$(dc config)" || die "docker-compose.yml hoặc .env không hợp lệ"
  grep -qx 'name: pps-english-production' <<<"$conf" || die "APP_ENV trong .env phải là production"
  bad="$(grep -E '^ +[A-Z_]+: .*change-me|^ +PAYMENT_FAKE_ENABLED: "?true"?$|^ +(AI_PROVIDER|SPEAKING_ENGINE|PRONUNCIATION_ENGINE|PAYMENT_PROVIDER): "?fake"?$|^ +MAIL_HOST: "?localhost"?$|^ +MAIL_FROM: .*@localhost' <<<"$conf" \
    | sed -E 's/^ +([A-Z_]+):.*/\1/' | sort -u | tr '\n' ' ' || true)"
  bad+="$(grep -E '^ +(APP_BASE_URL|MINIO_PUBLIC_URL): ' <<<"$conf" | grep -v ': https://' | sed -E 's/^ +([A-Z_]+):.*/\1/' | sort -u | tr '\n' ' ' || true)"
  [ -z "$bad" ] || die "giá trị mẫu, giả hoặc chưa phải https trong .env production: $bad"
  grep -q 'create_host_path: false' <<<"$conf" \
    || log "WARNING: chưa có docker-compose.override.yml, dữ liệu không nằm trên vùng mã hóa (docs/disk-encryption.md)" >&2
}

# Tag của container backend đang chạy, "none" khi chưa có (lần deploy đầu).
running_tag() {
  local id img
  id="$(dc ps -q backend 2>/dev/null || true)"
  [ -n "$id" ] || { echo none; return; }
  img="$(docker inspect -f '{{.Config.Image}}' "$id" 2>/dev/null || true)"
  img="${img##*:}"
  echo "${img//[^A-Za-z0-9._-]/_}"
}

backup_db() {
  if [ -z "$(dc ps --status running -q db 2>/dev/null || true)" ]; then
    log "chưa có container db đang chạy (lần deploy đầu), bỏ qua sao lưu"
    return 0
  fi
  local dir="$DEPLOY_PATH/backups" name tmp
  umask 077 # dump chưa mã hóa: chỉ user deploy đọc được
  mkdir -p "$dir"
  name="pre-$(date -u +%Y%m%d-%H%M%S)-$(running_tag).dump"
  tmp="$dir/.$name.part"
  trap 'rm -f "$tmp"' EXIT
  log "sao lưu DB -> $dir/$name"
  # timeout ngoài chỉ giết client exec, nên pg_dump trong container cũng có timeout riêng.
  # Biến POSTGRES_* được mở rộng trong container db, nên để nháy đơn.
  # shellcheck disable=SC2016
  timeout -k 10 "$BACKUP_TIMEOUT" \
    docker compose exec -T db timeout "$BACKUP_TIMEOUT" sh -c 'exec pg_dump -U "$POSTGRES_USER" -Fc "$POSTGRES_DB"' > "$tmp" \
    || die "pg_dump lỗi, dừng deploy (chưa đổi phiên bản nào)"
  [ -s "$tmp" ] || die "bản sao lưu rỗng, dừng deploy"
  mv "$tmp" "$dir/$name"
  trap - EXIT
  log "sao lưu xong ($(stat -c %s "$dir/$name") byte)"
  # Tên có thời gian dạng cố định nên sắp xếp theo tên là theo thời gian.
  find "$dir" -maxdepth 1 -name 'pre-*.dump' -printf '%f\n' | sort -r | tail -n +"$((BACKUP_KEEP + 1))" \
    | while read -r f; do rm -f "$dir/$f"; log "xóa bản sao lưu cũ $f"; done
  # .part mồ côi do tiến trình bị kill
  find "$dir" -maxdepth 1 -name '.pre-*.part' -mmin +60 -delete
}

# Thay dòng TAG= trong .env (thêm nếu chưa có), giữ nguyên các dòng khác.
# Ghi ra file tạm rồi mv: user deploy chỉ cần quyền ghi thư mục, không cần quyền ghi .env (có thể do root tạo).
save_tag() {
  local env="$DEPLOY_PATH/.env" src tmp
  src="$env"; [ -f "$env" ] || src=/dev/null
  tmp="$(mktemp "$env.XXXXXX")" # quyền 600 khi chưa có .env (chứa mật khẩu)
  [ -f "$env" ] && chmod --reference="$env" "$tmp" # có rồi thì giữ quyền cũ cho user/cron khác đang đọc
  if awk -v tag="$TAG" '
      /^(export[ \t]+)?TAG=/ { if (!done) print "TAG=" tag; done = 1; next }
      { print }
      END { if (!done) print "TAG=" tag }' "$src" > "$tmp" && mv "$tmp" "$env"; then
    log "ghi TAG=$TAG vào $env"
  else
    rm -f "$tmp"
    return 1
  fi
}

on_fail() {
  log "ERROR: deploy $TAG không healthy sau ${HEALTH_TIMEOUT}s" >&2
  dc ps -a || true
  dc logs --no-color --tail=200 backend || true
  log "Quay lại bản trước: chạy lại workflow 'Docker publish & deploy' với rollback_tag là tag cũ (xem $DEPLOY_PATH/deploy-history.log)." >&2
  exit 1
}

check_health() {
  # compose healthcheck của backend đã gọi /actuator/health; kiểm lại để log rõ trạng thái UP.
  local body
  body="$(dc exec -T backend wget -qO- -T 5 http://localhost:8080/actuator/health 2>/dev/null || true)"
  log "backend /actuator/health: ${body:-<không phản hồi>}"
  [[ "$body" == *'"status":"UP"'* ]] || on_fail
  # Container web "Started" chưa chắc nginx đã nghe cổng 80, nên thử lại tới WEB_TIMEOUT.
  # 127.0.0.1 thay cho localhost: localhost có thể ra ::1 trong khi nginx chỉ nghe IPv4.
  local waited=0
  until dc exec -T web wget -qO /dev/null -T 5 http://127.0.0.1/ 2>/dev/null; do
    if [ "$waited" -ge "$WEB_TIMEOUT" ]; then
      log "web không trả trang chủ sau ${WEB_TIMEOUT}s" >&2
      on_fail
    fi
    sleep 2
    waited=$((waited + 2))
  done
}

# Xóa tag cũ của image ứng dụng (cùng tiền tố môi trường), giữ IMAGE_KEEP bản mới nhất.
# Không dùng prune -a vì máy chủ dùng chung với dự án khác.
prune_images() {
  local env_prefix="${TAG%%-*}-" repo
  dc config --images | grep -F ":$TAG" | while read -r img; do
    repo="${img%:*}"
    # docker images liệt kê mới nhất trước
    docker images "$repo" --format '{{.Tag}}' \
      | grep -E "^${env_prefix}[0-9a-f]{7,40}$" | grep -vxF "$TAG" | tail -n +"$((IMAGE_KEEP + 1))" \
      | while read -r old; do docker rmi "$repo:$old" >/dev/null 2>&1 && log "xóa image cũ $repo:$old" || true; done
  done
  docker image prune -f >/dev/null
}

log "deploy $TAG vào $DEPLOY_PATH (đang chạy: $(running_tag))"
if [[ "$TAG" == prod-* ]]; then check_prod_env; fi
dc pull
backup_db
dc up -d --wait --wait-timeout "$HEALTH_TIMEOUT" || on_fail
check_health
# Bản mới đã chạy healthy, lỗi ghi .env không làm hỏng deploy; chỉ là "compose up -d" chạy tay sẽ dùng tag cũ.
save_tag || log "WARNING: không ghi được TAG vào .env; chạy compose bằng tay cần TAG=$TAG ở đầu lệnh" >&2
echo "$(date -u +%FT%TZ) $TAG" >> "$DEPLOY_PATH/deploy-history.log"
# Dọn image chỉ để tiết kiệm đĩa: lỗi ở đây không làm hỏng một lần deploy đã healthy.
prune_images || log "dọn image cũ lỗi, bỏ qua"
log "xong: $TAG đang chạy"
