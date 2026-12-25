#!/usr/bin/env bash
set +x
set -euo pipefail

die() { echo "$*" >&2; exit 1; }

validate_target() {
    local origin=${BASE_URL,,} host domain
    local origin_pattern='^https?://(\[::1\]|[a-z0-9]([a-z0-9.-]*[a-z0-9])?)(:[0-9]{1,5})?/?$'
    [[ $origin =~ $origin_pattern ]] || die 'BASE_URL phải là HTTP(S) origin, không có thông tin đăng nhập hoặc đường dẫn.'
    host=${BASH_REMATCH[1]}
    local -a production_hosts=()
    IFS=, read -r -a production_hosts <<< "${PRODUCTION_HOSTS,,}"
    for domain in "${production_hosts[@]}"; do
        domain=${domain%.}
        [[ $domain =~ ^[a-z0-9][a-z0-9.-]*\.[a-z0-9]+$ ]] || die 'PRODUCTION_HOSTS phải là danh sách hostname, phân cách bằng dấu phẩy.'
        [[ $host != "$domain" && $host != *."$domain" ]] || die 'Từ chối chạy trên domain production.'
    done
    case $host in
        localhost|127.0.0.1|\[::1\]) ;;
        *)
            [[ ${ALLOW_REMOTE:-0} == 1 ]] || die 'BASE_URL ngoài loopback cần ALLOW_REMOTE=1.'
            [[ ${#production_hosts[@]} -gt 0 ]] || die 'Khai báo đầy đủ domain production trong PRODUCTION_HOSTS trước khi chạy từ xa.'
            [[ $origin == https://* ]] || die 'BASE_URL từ xa cần HTTPS để bảo vệ thông tin đăng nhập thử.'
            ;;
    esac
    BASE_URL=${origin%/}
}

compose() { docker compose -p "$LT_PREFIX" -f compose.yml "$@"; }

cleanup() {
    local result=$?
    if ! compose down --volumes --rmi local; then
        echo "Chưa dọn được project thử $LT_PREFIX." >&2
        result=1
    fi
    exit "$result"
}

main() {
    local mode=${1:-smoke} scenario=${2:-both} classes=50 class_size=30 result=0 existing
    [[ $# -le 2 ]] || die 'Cách dùng: bash run.sh [smoke|full] [mixed|burst|both]'
    case $mode in
        smoke) classes=1; class_size=3; export LT_SMOKE=1 ;;
        full) export LT_SMOKE=0 ;;
        *) die 'Chế độ phải là smoke hoặc full.' ;;
    esac
    case $scenario in mixed|burst|both) ;; *) die 'Kịch bản phải là mixed, burst hoặc both.' ;; esac
    if [[ $mode == full && $scenario != burst ]]; then
        [[ ${MIX_WEIGHTS:-} =~ ^[1-9][0-9]{0,3}(,[1-9][0-9]{0,3}){3}$ ]] \
            || die 'Đặt MIX_WEIGHTS theo tỷ lệ đã duyệt: trang chủ,danh mục,lộ trình,làm bài.'
    fi

    export BASE_URL=${BASE_URL-http://localhost:8080} PRODUCTION_HOSTS=${PRODUCTION_HOSTS:-}
    validate_target
    cd "$(dirname "${BASH_SOURCE[0]}")"
    export COMPOSE_DISABLE_ENV_FILE=1 MSYS_NO_PATHCONV=1
    export LT_PREFIX="pps-load-$(openssl rand -hex 6)"
    [[ $LT_PREFIX =~ ^pps-load-[0-9a-f]{12}$ ]] || die 'Không tạo được tiền tố thử.'
    LT_PASSWORD=$(openssl rand -hex 24)
    LT_DB_PASSWORD=$(openssl rand -hex 24)
    LT_JWT_SECRET=$(openssl rand -hex 32)
    LT_STORAGE_PASSWORD=$(openssl rand -hex 24)
    export LT_PASSWORD LT_DB_PASSWORD LT_JWT_SECRET LT_STORAGE_PASSWORD

    existing=$(compose ps --all --quiet)
    [[ -z $existing ]] || die 'Tên project thử đã tồn tại.'
    echo "Project thử $LT_PREFIX"
    trap cleanup EXIT
    trap 'exit 130' INT
    trap 'exit 143' TERM
    compose up --build --wait --wait-timeout 360 backend
    LT_FIXTURE=$(compose exec -T db psql -X -qAt -h /var/run/postgresql -U loadtest -d "$LT_PREFIX" \
        -v ON_ERROR_STOP=1 -v prefix="$LT_PREFIX" -v classes="$classes" -v class_size="$class_size" < seed.sql)
    export LT_FIXTURE

    if [[ $scenario != burst ]]; then
        LT_SCENARIO=mixed compose run --rm --no-deps -T k6 run /load-test/scenarios.js || result=1
    fi
    if [[ $scenario != mixed ]]; then
        LT_SCENARIO=burst compose run --rm --no-deps -T k6 run /load-test/scenarios.js || result=1
    fi
    return "$result"
}

if [[ ${BASH_SOURCE[0]} == "$0" ]]; then
    main "$@"
fi
