#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
. ./run.sh

target() (
    BASE_URL=$1 ALLOW_REMOTE=${2:-0} PRODUCTION_HOSTS=${3:-}
    validate_target
    echo "$BASE_URL"
)

reject() {
    if target "$@" >/dev/null 2>&1; then
        die "Chốt an toàn đã chấp nhận đích phải chặn: $1"
    fi
}

[[ $(target 'http://LOCALHOST:8080/') == 'http://localhost:8080' ]]
[[ $(target 'http://127.0.0.1:8080') == 'http://127.0.0.1:8080' ]]
[[ $(target 'http://[::1]:8080') == 'http://[::1]:8080' ]]
[[ $(target 'https://load.example.test' 1 'example.com,prod.example.test') == 'https://load.example.test' ]]
reject 'https://load.example.test'
reject 'https://load.example.test' 1
reject 'http://load.example.test' 1 'prod.example.test'
reject 'https://prod.example.test' 1 'prod.example.test'
reject 'https://API.PROD.EXAMPLE.TEST:443/' 1 'prod.example.test.'
reject 'https://prod.example.test.' 1 'prod.example.test'
reject 'http://localhost@prod.example.test'
reject 'http://localhost/path'
reject 'http://localhost?host=prod.example.test'
reject 'http://localhost.evil.example.test'
reject '//prod.example.test'
echo 'Các chốt an toàn cho BASE_URL đạt.'
