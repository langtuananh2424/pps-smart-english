# Nạp các tệp của R__demo_assets.sql vào bucket MinIO của Docker Compose dev.
$ErrorActionPreference = 'Stop'
$compose = Join-Path (Split-Path $PSScriptRoot -Parent) 'docker-compose.yml'
$source = Join-Path $PSScriptRoot 'demo-media'
$bucket = docker compose -f $compose exec -T backend printenv MINIO_BUCKET
if ($LASTEXITCODE -ne 0 -or -not $bucket) { throw 'Khởi động backend dev để đọc tên bucket.' }

docker compose -f $compose cp $source 'minio:/tmp/'
if ($LASTEXITCODE -ne 0) { throw 'Không thể chuyển các tệp mẫu vào container MinIO.' }

# Đọc thông tin đăng nhập bên trong container. Chỉ nạp tệp mới của bộ học liệu này.
$upload = @'
set -eu
mc alias set seed http://localhost:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" >/dev/null
mc mb --ignore-existing "seed/$1" >/dev/null
for file in /tmp/demo-media/*.webp /tmp/demo-media/*.mp3 /tmp/demo-media/*.mp4; do
  case "$file" in
    *.webp) mime=image/webp ;;
    *.mp3) mime=audio/mpeg ;;
    *.mp4) mime=video/mp4 ;;
  esac
  dest="seed/$1/demo/pps-curriculum/${file##*/}"
  if ! mc stat "$dest" >/dev/null 2>&1; then
    mc cp --attr "Content-Type=$mime" "$file" "$dest"
  fi
  mc stat "$dest" >/dev/null
done
# Ảnh của R__demo_z_begin_full.sql nằm ở demo/begin/.
for file in /tmp/demo-media/begin/*.webp; do
  dest="seed/$1/demo/begin/${file##*/}"
  if ! mc stat "$dest" >/dev/null 2>&1; then
    mc cp --attr "Content-Type=image/webp" "$file" "$dest"
  fi
  mc stat "$dest" >/dev/null
done
'@
docker compose -f $compose exec -T minio sh -c ($upload -replace "`r", '') 'seed-demo' $bucket.Trim()
if ($LASTEXITCODE -ne 0) { throw 'Nạp hoặc kiểm tra tệp mẫu thất bại.' }
