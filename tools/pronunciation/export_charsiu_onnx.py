"""Xuất mô hình âm vị Charsiu base sang ONNX cho chấm phát âm từng từ trên web (FR-AI-05, D-236).

Chạy một lần trên máy có mạng tới Hugging Face, rồi chép thư mục kết quả lên máy chủ (xem README.md cạnh file này):

    python3 -m venv .venv && . .venv/bin/activate
    pip install torch --index-url https://download.pytorch.org/whl/cpu
    pip install "transformers>=4.44" onnx "onnxruntime>=1.19" numpy soundfile
    python3 tools/pronunciation/export_charsiu_onnx.py --out out/pronunciation [--sample tu.wav]

Ra: model.onnx (int8, chỉ lượng tử MatMul), model.fp32.onnx, vocab.json. --sample là file wav 16 kHz một kênh
đọc một từ, để so int8 với fp32 trên giọng thật; không có thì so trên tiếng ồn ngẫu nhiên (chỉ kiểm được độ lệch số).
"""
import argparse
import json
from pathlib import Path

import numpy as np

MODEL_ID = "charsiu/en_w2v2_ctc_libris_and_cv"
TOKENIZER_ID = "charsiu/tokenizer_en_cmu"  # mô hình không kèm vocab; bộ xử lý của Charsiu lấy từ repo này
ARPABET = set("AA AE AH AO AW AY B CH D DH EH ER EY F G HH IH IY JH K L M N NG OW OY P R S SH T TH UH UW V W Y Z ZH".split())
BLANK_TOKENS = ("[PAD]", "<pad>")


def fit_vocab_to_model(vocab, vocab_size):
    """Khớp vocab của tokenizer với số lớp đầu ra (logits) của mô hình; trả (vocab đã lọc, token bị bỏ).

    tokenizer_en_cmu có 44 token nhưng mô hình chỉ có 42 lớp: <s> và </s> được thêm vào tokenizer với id 42, 43,
    mô hình không bao giờ sinh ra. Bỏ các token có id >= vocab_size, miễn token bị bỏ không phải âm ARPAbet hay
    blank; web (vocab.ts) coi số token là số lớp tối thiểu của logits nên vocab.json phải đúng vocab_size token.
    """
    kept = {token: i for token, i in vocab.items() if i < vocab_size}
    dropped = sorted((token for token, i in vocab.items() if i >= vocab_size), key=vocab.get)

    needed = [t for t in dropped if t.upper() in ARPABET or t in BLANK_TOKENS]
    if needed:
        raise SystemExit(
            f"Mô hình có {vocab_size} lớp nhưng các token cần dùng nằm ngoài khoảng đó: {needed}. "
            "Tokenizer và mô hình không cùng bộ token, đừng dùng cặp này."
        )

    ids = sorted(kept.values())
    if ids != list(range(vocab_size)):
        raise SystemExit(
            f"id trong vocab phải là 0..{vocab_size - 1}, mỗi id đúng một token; đang có {len(ids)} id, "
            f"thiếu {sorted(set(range(vocab_size)) - set(ids))[:10]}. Lớp đầu ra không có token thì web không biết là âm gì."
        )

    missing = ARPABET - {t.upper() for t in kept}
    if missing:
        raise SystemExit(f"vocab thiếu âm: {sorted(missing)}")
    if not any(t in kept for t in BLANK_TOKENS):
        raise SystemExit("vocab không có token blank [PAD]/<pad>")

    return dict(sorted(kept.items(), key=lambda item: item[1])), dropped


def load_audio(path):
    if path is None:
        return np.random.default_rng(0).standard_normal(16000 * 2).astype(np.float32) * 0.1
    import soundfile as sf

    audio, sr = sf.read(path, dtype="float32")
    if audio.ndim > 1:
        audio = audio.mean(axis=1)
    if sr != 16000:
        raise SystemExit(f"{path}: cần 16 kHz, file là {sr} Hz")
    return audio


def normalize(audio):
    # Như Wav2Vec2FeatureExtractor(do_normalize=True); web làm cùng phép này trong audio.ts.
    return ((audio - audio.mean()) / np.sqrt(audio.var() + 1e-7)).astype(np.float32)[None, :]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="out/pronunciation")
    ap.add_argument("--sample", help="wav 16 kHz một kênh để so int8 với fp32")
    args = ap.parse_args()
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)

    import torch
    from transformers import Wav2Vec2CTCTokenizer, Wav2Vec2ForCTC

    tokenizer = Wav2Vec2CTCTokenizer.from_pretrained(TOKENIZER_ID)
    model = Wav2Vec2ForCTC.from_pretrained(MODEL_ID).eval()
    vocab, dropped = fit_vocab_to_model(tokenizer.get_vocab(), model.config.vocab_size)
    if dropped:
        print(f"Bỏ token mô hình không sinh ra (id >= {model.config.vocab_size}): {dropped}")
    (out / "vocab.json").write_text(json.dumps(vocab, ensure_ascii=False, indent=1) + "\n")

    fp32 = out / "model.fp32.onnx"
    dummy = torch.zeros(1, 16000)
    torch.onnx.export(
        model, (dummy,), str(fp32), input_names=["input_values"], output_names=["logits"],
        dynamic_axes={"input_values": {0: "batch", 1: "samples"}, "logits": {0: "batch", 1: "frames"}},
        opset_version=17, do_constant_folding=True, dynamo=False,
    )

    from onnxruntime.quantization import QuantType, quantize_dynamic

    int8 = out / "model.onnx"
    # Chỉ lượng tử MatMul: lượng tử cả Conv của bộ trích đặc trưng làm onnxruntime-web lỗi (ghi nhận ở bản ONNX của speako).
    quantize_dynamic(str(fp32), str(int8), op_types_to_quantize=["MatMul"], weight_type=QuantType.QInt8)

    import onnxruntime as ort

    x = normalize(load_audio(args.sample))
    with torch.no_grad():
        ref = model(torch.from_numpy(x)).logits.numpy()
    run = lambda p: ort.InferenceSession(str(p), providers=["CPUExecutionProvider"]).run(None, {"input_values": x})[0]
    a, b = run(fp32), run(int8)
    print(f"fp32 ONNX vs PyTorch: max |Δlogit| = {np.abs(a - ref).max():.2e}")
    print(f"int8 vs fp32: argmax khớp {np.mean(a.argmax(-1) == b.argmax(-1)) * 100:.1f}% của {a.shape[1]} khung")
    for p in (int8, fp32):
        print(f"{p.name}: {p.stat().st_size / 1e6:.1f} MB")
    print(f"Chép {int8.name} và vocab.json lên máy chủ (README.md).")


if __name__ == "__main__":
    main()
