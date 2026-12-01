# Cấu hình chung cho các script sao lưu (NFR-AVAIL-02). Được source, không chạy riêng.
# Biến lấy từ môi trường hoặc file BACKUP_ENV_FILE (không nằm trong repo).
[ -f "${BACKUP_ENV_FILE:-/opt/pps-smart-english/backup.env}" ] && . "${BACKUP_ENV_FILE:-/opt/pps-smart-english/backup.env}"

BACKUP_DIR="${BACKUP_DIR:-/mnt/pps-backup}"
BACKUP_TIMEOUT="${BACKUP_TIMEOUT:-3600}"        # giây; quá hạn thì dừng, không treo mãi
BACKUP_MAX_AGE_HOURS="${BACKUP_MAX_AGE_HOURS:-26}"
BACKUP_KEEP_DAILY="${BACKUP_KEEP_DAILY:-7}"
BACKUP_KEEP_WEEKLY="${BACKUP_KEEP_WEEKLY:-4}"
BACKUP_R2_ENABLED="${BACKUP_R2_ENABLED:-false}"
# Thư mục chứa docker-compose.yml + .env của môi trường cần sao lưu
COMPOSE_DIR="${COMPOSE_DIR:-/opt/pps-smart-english/production}"
STAMP_FILE="$BACKUP_DIR/last_success"

log() { echo "$(date -u +%FT%TZ) backup: $*"; }
die() { log "ERROR: $*" >&2; exit 1; }
