# Mô hình chấm phát âm từng từ (FR-AI-05)

**Từ D-242 (2026-12-20):** chấm trên máy chủ bằng `facebook/wav2vec2-lv-60-espeak-cv-ft` của speaking engine (cổng `/v1/phone-gop`),
web không tải mô hình. Các mục 1–2 dưới đây chỉ dùng khi build web với `VITE_PRONUNCIATION_RUNTIME=browser` (đường chạy trên trình duyệt,
D-239); script xuất hiện tại là cho Charsiu, chưa có bản cho lv-60.

## 0. Từ điển âm IPA espeak (D-242)

Chuỗi âm chấm điểm là token espeak-ng en-us không dấu nhấn, đúng bộ token của lv-60. Từ điển `Backend/src/main/resources/pronunciation/espeak-en-us.tsv`
sinh từ danh sách từ của CMUdict, dùng đúng phiên bản speaking engine (espeak-ng 1.51 của Ubuntu 24.04, phonemizer 3.4.0):

```bash
sudo apt-get install espeak-ng
python3 -m venv .venv && .venv/bin/pip install phonemizer==3.4.0
.venv/bin/python tools/pronunciation/build_espeak_lexicon.py
```

Dòng cuối in bộ token; khác bộ trong `IpaPhones.PHONES` (backend) và `MODEL_PHONES` (web) thì cập nhật cả hai (test `EspeakLexiconTest` báo lệch).
espeak-ng và phonemizer theo GPL-3.0, chỉ dùng để sinh file dữ liệu này.

Web cũ chấm trên máy học viên bằng mô hình âm vị Charsiu base (D-236) chạy trong Web Worker (D-239).
File mô hình không nằm trong repo và không nằm trong image web: phải xuất một lần rồi đặt lên máy chủ.

## 1. Xuất mô hình

Trên máy có mạng tới Hugging Face, Python 3.10+:

```bash
python3 -m venv .venv && . .venv/bin/activate
pip install "torch>=2.5" "transformers>=4.44" onnx "onnxruntime>=1.19" numpy soundfile
python3 tools/pronunciation/export_charsiu_onnx.py --out out/pronunciation --sample mot-tu.wav
```

`--sample` là file wav 16 kHz một kênh đọc một từ. Script in độ lệch ONNX so với PyTorch và tỉ lệ khung int8 khớp fp32.
Kết quả: `model.onnx` (int8, dùng cho web), `model.fp32.onnx` (để so), `vocab.json`.

## 2. Đặt lên máy chủ

Compose mount `PRONUNCIATION_MODEL_DIR` (mặc định `./models/pronunciation` cạnh `docker-compose.yml`) vào web tại
`/models/pronunciation/`. Ví dụ với staging:

```bash
mkdir -p /opt/pps-smart-english/staging/models/pronunciation
cp out/pronunciation/model.onnx out/pronunciation/vocab.json /opt/pps-smart-english/staging/models/pronunciation/
docker compose up -d web   # tạo lại container để nhận volume nếu lần đầu
curl -I https://<domain-web>/models/pronunciation/model.onnx   # phải 200, không phải text/html
```

Chưa có file thì nút "Luyện phát âm" báo "Chưa có mô hình chấm phát âm, thử lại sau"; phần còn lại của web vẫn chạy.
Muốn để file ở nơi khác (MinIO, CDN) thì đặt `VITE_PRONUNCIATION_MODEL_URL`, `VITE_PRONUNCIATION_VOCAB_URL` lúc build web
và bật CORS cho domain web.

Đổi sang file mô hình khác thì tăng tên cache `pps-pronunciation-v1` trong `Web/src/features/pronunciation/config.ts`,
vì trình duyệt đã giữ bản cũ trong Cache API.

## 3. Còn mở

- Giấy phép trọng số Charsiu: kho code ghi MIT, trang mô hình không ghi. Xác nhận trước khi dùng thương mại (D-236).
- Chưa đo trên thiết bị thật: thời gian chạy trong Web Worker một luồng, bộ nhớ, độ khớp int8 trên giọng người Việt (D-29).
- Thang điểm 0–100 là `100·exp(GOP)` chưa hiệu chỉnh theo điểm giáo viên (Q-34 hoãn).

## 4. Đáp án tham chiếu của module gop

`gop_reference.py` duyệt hết mọi đường khung để sinh `Web/src/features/pronunciation/gop.vectors.json`.
Sửa công thức GOP thì sửa cả hai bên rồi chạy lại `python3 tools/pronunciation/gop_reference.py`.
