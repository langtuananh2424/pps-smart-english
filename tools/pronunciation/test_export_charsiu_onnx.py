"""Kiểm phần lọc vocab của export_charsiu_onnx.py, không cần torch hay mạng.

    python3 -m unittest tools/pronunciation/test_export_charsiu_onnx.py
"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from export_charsiu_onnx import ARPABET, fit_vocab_to_model  # noqa: E402


def charsiu_like_vocab():
    # Giống tokenizer_en_cmu: 42 token khớp mô hình, rồi <s>, </s> thêm vào sau với id 42, 43.
    tokens = ["[PAD]", "[UNK]", "|"] + sorted(ARPABET)
    vocab = {t: i for i, t in enumerate(tokens)}
    vocab["<s>"] = len(tokens)
    vocab["</s>"] = len(tokens) + 1
    return vocab


class FitVocabToModelTest(unittest.TestCase):
    def test_drops_bos_eos_beyond_model_classes(self):
        vocab, dropped = fit_vocab_to_model(charsiu_like_vocab(), 42)
        self.assertEqual(dropped, ["<s>", "</s>"])
        self.assertEqual(len(vocab), 42)
        self.assertEqual(sorted(vocab.values()), list(range(42)))
        self.assertEqual(list(vocab.values()), sorted(vocab.values()))  # ghi theo thứ tự id

    def test_keeps_vocab_that_already_matches(self):
        full = charsiu_like_vocab()
        vocab, dropped = fit_vocab_to_model(full, 44)
        self.assertEqual(dropped, [])
        self.assertEqual(vocab, full)

    def test_refuses_to_drop_a_phone(self):
        vocab = charsiu_like_vocab()
        vocab["ZH"], vocab["<s>"] = vocab["<s>"], vocab["ZH"]
        with self.assertRaises(SystemExit) as e:
            fit_vocab_to_model(vocab, 42)
        self.assertIn("ZH", str(e.exception))

    def test_refuses_to_drop_blank(self):
        vocab = charsiu_like_vocab()
        vocab["[PAD]"], vocab["</s>"] = vocab["</s>"], vocab["[PAD]"]
        with self.assertRaises(SystemExit) as e:
            fit_vocab_to_model(vocab, 42)
        self.assertIn("[PAD]", str(e.exception))

    def test_refuses_gap_in_ids(self):
        vocab = charsiu_like_vocab()
        del vocab["[UNK]"]
        with self.assertRaises(SystemExit) as e:
            fit_vocab_to_model(vocab, 42)
        self.assertIn("thiếu [1]", str(e.exception))

    def test_refuses_model_with_more_classes_than_tokens(self):
        with self.assertRaises(SystemExit):
            fit_vocab_to_model(charsiu_like_vocab(), 50)


if __name__ == "__main__":
    unittest.main()
