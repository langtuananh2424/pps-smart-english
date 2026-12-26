#!/usr/bin/env bash
# pass() luôn trả 0 nên mẫu "A && pass || fail" an toàn.
# shellcheck disable=SC2015
# Tự kiểm deploy.sh với Docker thật: registry local, PostgreSQL thật, backend/web giả bằng busybox.
# Compose ở đây là bản thu gọn (db, backend, web) cùng tên service và healthcheck với docker-compose.prod.yml.
# Cần docker + compose v2. Ảnh nền đổi được qua TEST_*_IMAGE khi Docker Hub giới hạn lượt tải.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
PG_IMAGE="${TEST_PG_IMAGE:-postgres:17-alpine}"
BUSYBOX_IMAGE="${TEST_BUSYBOX_IMAGE:-busybox:1.37}"
REGISTRY_IMAGE="${TEST_REGISTRY_IMAGE:-registry:2}"

work="$(mktemp -d)"
reg=""
fails=0
cleanup() {
  (cd "$work/env" 2>/dev/null && docker compose down -v --remove-orphans >/dev/null 2>&1) || true
  [ -n "$reg" ] && docker rm -f "$reg" >/dev/null 2>&1 || true
  docker images --format '{{.Repository}}:{{.Tag}}' | grep -F "$prefix/" | xargs -r docker rmi >/dev/null 2>&1 || true
  rm -rf "$work"
}
trap cleanup EXIT
pass() { echo "PASS: $*"; }
fail() { echo "FAIL: $*" >&2; fails=$((fails + 1)); }

reg="$(docker run -d -p 127.0.0.1:0:5000 "$REGISTRY_IMAGE")"
port="$(docker port "$reg" 5000/tcp | head -1 | sed 's/.*://')"
prefix="127.0.0.1:$port/deploytest"
for _ in $(seq 1 30); do curl -fsS "http://127.0.0.1:$port/v2/" >/dev/null 2>&1 && break; sleep 0.5; done

# Ảnh giả: backend trả health theo biến thể, web trả trang chủ.
build() { # <service> <tag> <health body | crash>
  local d="$work/img/$1-$2"
  mkdir -p "$d/www/actuator"
  if [ "$3" = crash ]; then
    printf 'FROM %s\nCMD ["sh","-c","exit 1"]\n' "$BUSYBOX_IMAGE" > "$d/Dockerfile"
  else
    echo "$3" > "$d/www/actuator/health"
    echo ok > "$d/www/index.html"
    local p=8080; [ "$1" = web ] && p=80
    case "$3" in
      # web chậm: nginx thật cần một lúc sau "Started" mới nghe cổng; web treo: chạy nhưng không bao giờ trả trang
      slow) printf 'FROM %s\nCOPY www /www\nCMD ["sh","-c","sleep 4; exec httpd -f -p %s -h /www"]\n' "$BUSYBOX_IMAGE" "$p" > "$d/Dockerfile" ;;
      hang) printf 'FROM %s\nCMD ["sleep","3600"]\n' "$BUSYBOX_IMAGE" > "$d/Dockerfile" ;;
      *) printf 'FROM %s\nCOPY www /www\nCMD ["httpd","-f","-p","%s","-h","/www"]\n' "$BUSYBOX_IMAGE" "$p" > "$d/Dockerfile" ;;
    esac
  fi
  docker build -q -t "$prefix/$1:$2" "$d" >/dev/null
  docker push -q "$prefix/$1:$2" >/dev/null
}
up='{"status":"UP"}'
for t in staging-aaaaaaa staging-bbbbbbb staging-ccccccc staging-ddddddd; do build web "$t" ok; done
build backend staging-aaaaaaa "$up"
build backend staging-bbbbbbb "$up"
build backend staging-ccccccc '{"status":"DOWN"}'
build backend staging-ddddddd crash
build web staging-fffffff slow
build backend staging-fffffff "$up"
build web staging-1111111 hang
build backend staging-1111111 "$up"

mkdir -p "$work/env"
cat > "$work/env/docker-compose.yml" <<EOF
name: pps-deploytest
services:
  db:
    image: $PG_IMAGE
    environment:
      POSTGRES_DB: pps
      POSTGRES_USER: pps
      POSTGRES_PASSWORD: \${POSTGRES_PASSWORD}
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U pps -d pps"]
      interval: 2s
      retries: 15
  backend:
    image: \${IMAGE_PREFIX}/backend:\${TAG:-latest}
    restart: unless-stopped
    depends_on:
      db:
        condition: service_healthy
    healthcheck:
      test: ["CMD-SHELL", "wget -qO- http://localhost:8080/actuator/health || exit 1"]
      interval: 2s
      retries: 5
  web:
    image: \${IMAGE_PREFIX}/web:\${TAG:-latest}
    depends_on:
      backend:
        condition: service_healthy
EOF
# TAG trong .env trỏ tới tag không có trên registry: deploy chỉ chạy được nếu TAG của shell ghi đè.
printf 'IMAGE_PREFIX=%s\nPOSTGRES_PASSWORD=test\nTAG=staging-latest\n' "$prefix" > "$work/env/.env"
chmod 640 "$work/env/.env"

dep() { DEPLOY_PATH="$work/env" TAG="$1" HEALTH_TIMEOUT="${HT:-60}" BACKUP_KEEP=3 IMAGE_KEEP=1 "$here/deploy.sh" > "$work/out" 2>&1; }
dc() { (cd "$work/env" && docker compose "$@"); }
backend_tag() { local id; id="$(dc ps -q backend)"; [ -n "$id" ] && docker inspect -f '{{.Config.Image}}' "$id" | sed 's/.*://'; }
backups() { find "$work/env/backups" -maxdepth 1 -name 'pre-*.dump' 2>/dev/null | wc -l; }

if dep latest; then fail "TAG sai dạng phải bị từ chối"; else pass "từ chối TAG sai dạng"; fi
[ -z "$(dc ps -q)" ] && pass "TAG sai dạng không khởi động gì" || fail "TAG sai dạng đã khởi động container"

if dep staging-aaaaaaa; then pass "deploy lần đầu (chưa có db)"; else fail "deploy lần đầu"; cat "$work/out"; fi
grep -q "bỏ qua sao lưu" "$work/out" && [ "$(backups)" -eq 0 ] && pass "lần đầu bỏ qua sao lưu" || fail "lần đầu không được sao lưu"
[ "$(backend_tag)" = staging-aaaaaaa ] && pass "chạy đúng tag sha thay cho TAG trong .env" || fail "tag đang chạy: $(backend_tag)"
grep -q 'staging-aaaaaaa' "$work/env/deploy-history.log" && pass "ghi deploy-history.log" || fail "thiếu deploy-history.log"
[ "$(stat -c %a "$work/env/.env")" = 640 ] && pass ".env giữ quyền cũ" || fail "quyền .env: $(stat -c %a "$work/env/.env")"
grep -qx 'TAG=staging-aaaaaaa' "$work/env/.env" && pass "ghi TAG đã deploy vào .env" || fail ".env: $(grep TAG "$work/env/.env")"
[ "$(grep -c '^TAG=' "$work/env/.env")" -eq 1 ] && grep -q '^POSTGRES_PASSWORD=test$' "$work/env/.env" && pass ".env giữ các dòng khác, một dòng TAG" || fail ".env sau deploy: $(cat "$work/env/.env")"

dc exec -T db psql -q -U pps -d pps -c "create table marker(v text); insert into marker values ('before-b');" >/dev/null
if dep staging-bbbbbbb; then pass "deploy bản mới"; else fail "deploy bản mới"; cat "$work/out"; fi
f="$(find "$work/env/backups" -name 'pre-*-staging-aaaaaaa.dump' | head -1)"
[ -n "$f" ] && pass "sao lưu trước deploy, tên ghi tag cũ" || fail "không có bản sao lưu mang tag cũ"
[ "$(stat -c %a "$work/env/backups")" = 700 ] && pass "thư mục sao lưu quyền 700" || fail "quyền thư mục sao lưu"
dc exec -T db pg_restore -l < "$f" | grep -q 'TABLE public marker' && pass "bản sao lưu đọc được và có dữ liệu" || fail "bản sao lưu không hợp lệ"

if dep staging-eeeeeee; then fail "tag không có trên registry phải lỗi"; else pass "tag không tồn tại: lỗi ở bước pull"; fi
[ "$(backend_tag)" = staging-bbbbbbb ] && [ "$(backups)" -eq 1 ] && pass "pull lỗi thì không sao lưu, không đổi bản đang chạy" || fail "pull lỗi đã đổi trạng thái"

if HT=30 dep staging-ccccccc; then fail "health DOWN phải làm deploy lỗi"; else pass "health DOWN: deploy lỗi"; fi
grep -q '"status":"DOWN"' "$work/out" && pass "log ghi body health" || fail "log thiếu body health"

if HT=20 dep staging-ddddddd; then fail "backend chết phải làm deploy lỗi"; else pass "backend chết: deploy lỗi"; fi
grep -q "không healthy" "$work/out" && pass "log ghi lý do và hướng dẫn rollback" || fail "log thiếu lý do lỗi"
grep -qx 'TAG=staging-bbbbbbb' "$work/env/.env" && pass "deploy lỗi không ghi TAG vào .env" || fail ".env sau deploy lỗi: $(grep TAG "$work/env/.env")"

if dep staging-fffffff; then pass "web chậm vài giây sau Started: deploy chờ được"; else fail "web chậm làm deploy lỗi"; cat "$work/out"; fi

if WEB_TIMEOUT=6 dep staging-1111111; then fail "web không trả trang phải làm deploy lỗi"; else pass "web treo: deploy lỗi"; fi
grep -q "web không trả trang chủ sau 6s" "$work/out" && pass "log ghi web không trả trang" || fail "log thiếu lý do web"

if dep staging-aaaaaaa; then pass "rollback về tag cũ"; else fail "rollback"; cat "$work/out"; fi
[ "$(backend_tag)" = staging-aaaaaaa ] && pass "đang chạy tag cũ sau rollback" || fail "sau rollback chạy $(backend_tag)"
[ "$(backups)" -eq 3 ] && pass "chỉ giữ BACKUP_KEEP=3 bản sao lưu" || fail "số bản sao lưu: $(backups)"
n="$(docker images "$prefix/backend" --format '{{.Tag}}' | grep -c '^staging-')"
[ "$n" -eq 2 ] && pass "dọn image cũ, giữ tag đang chạy + IMAGE_KEEP=1" || fail "số tag backend còn lại: $n"

# Production: chặn .env chép từ staging hoặc còn giá trị mẫu, trước khi pull. Tag prod-* không có trên registry nên
# .env hợp lệ sẽ qua bước kiểm rồi dừng ở pull.
cp "$work/env/docker-compose.yml" "$work/compose.bak"
prod_env() { # <tên project> <biến môi trường backend, mỗi dòng một biến>
  sed "s/^name: .*/name: $1/" "$work/compose.bak" | awk -v e="$2" '{ print } /^  backend:/ { print "    environment:"; print e }' > "$work/env/docker-compose.yml"
}
good='      APP_BASE_URL: https://a.example
      MINIO_PUBLIC_URL: https://m.example
      MAIL_HOST: smtp.example
      MAIL_FROM: no-reply@a.example
      PAYMENT_FAKE_ENABLED: "false"'
prod_env pps-english-staging "$good"
if dep prod-aaaaaaa; then fail "APP_ENV sai phải bị từ chối"; else grep -q "APP_ENV" "$work/out" && pass "production từ chối APP_ENV của staging" || fail "sai lý do: $(cat "$work/out")"; fi
prod_env pps-english-production '      APP_BASE_URL: http://a.example
      JWT_SECRET: change-me-bi-mat
      MAIL_HOST: localhost
      MAIL_FROM: no-reply@localhost
      PAYMENT_FAKE_ENABLED: "true"'
if dep prod-aaaaaaa; then fail "giá trị mẫu phải bị từ chối"; else pass "production từ chối giá trị mẫu"; fi
for v in APP_BASE_URL JWT_SECRET MAIL_HOST MAIL_FROM PAYMENT_FAKE_ENABLED; do grep -q "ERROR.*$v" "$work/out" && pass "báo tên $v" || fail "không báo $v"; done
grep -q "bi-mat" "$work/out" && fail "log lộ giá trị bí mật" || pass "log không in giá trị"
prod_env pps-english-production "$good"
if dep prod-aaaaaaa; then fail "tag prod không có trên registry phải lỗi"; else grep -q "trong .env production" "$work/out" && fail ".env hợp lệ bị từ chối: $(cat "$work/out")" || pass ".env production hợp lệ qua bước kiểm"; fi
cp "$work/compose.bak" "$work/env/docker-compose.yml"

# Chạy tay sau khi máy chủ khởi động lại: "docker compose up -d" không có TAG trong shell, registry không vào được
# (như root chưa đăng nhập GHCR) mà vẫn lên đúng tag đã deploy nhờ image có sẵn trên máy.
dc down >/dev/null 2>&1
docker stop "$reg" >/dev/null
if dc up -d --wait --wait-timeout 60 > "$work/out" 2>&1; then pass "compose up -d chạy tay không cần registry"; else fail "compose up -d chạy tay"; cat "$work/out"; fi
[ "$(backend_tag)" = staging-aaaaaaa ] && pass "compose up -d chạy tay dùng tag đã deploy" || fail "chạy tay ra tag $(backend_tag)"

[ "$fails" -eq 0 ] && echo "Tất cả kiểm tra đạt" || { echo "$fails kiểm tra lỗi" >&2; exit 1; }
