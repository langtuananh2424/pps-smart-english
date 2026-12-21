// D-242: bộ token âm tiếng Anh của mô hình lv-60 (espeak-ng en-us, không dấu nhấn), trùng IpaPhones.PHONES ở máy chủ. Chuỗi âm
// chấm điểm của từ là các token này cách nhau dấu cách ("h ə l oʊ"); máy chủ chỉ nhận heardAs trong bộ này.
export const MODEL_PHONES: ReadonlySet<string> = new Set([
  'aɪ', 'aɪə', 'aɪɚ', 'aʊ', 'b', 'd', 'dʒ', 'eɪ', 'f', 'h', 'i', 'iə', 'iː', 'iːː', 'j', 'k', 'l', 'm', 'n', 'nʲ', 'n̩', 'o', 'oʊ', 'oː',
  'oːɹ', 'p', 'r', 's', 't', 'tʃ', 'uː', 'v', 'w', 'x', 'z', 'æ', 'ð', 'ŋ', 'ɐ', 'ɑː', 'ɑːɹ', 'ɑ̃', 'ɔ', 'ɔɪ', 'ɔː', 'ɔːɹ', 'ɔ̃', 'ə', 'əl',
  'ɚ', 'ɛ', 'ɛɹ', 'ɜː', 'ɡ', 'ɡʲ', 'ɪ', 'ɪɹ', 'ɬ', 'ɹ', 'ɾ', 'ʃ', 'ʊ', 'ʊɹ', 'ʌ', 'ʒ', 'ʔ', 'θ', 'ᵻ',
])

/** Tách chuỗi âm thành token (gộp khoảng trắng, dạng Unicode NFC như máy chủ). */
export const phoneTokens = (phones: string): string[] => phones.normalize('NFC').trim().split(/\s+/).filter(Boolean)

/** Mọi token thuộc bộ âm của mô hình (chuỗi rỗng thì false). */
export const isModelPhones = (phones: string): boolean => {
  const t = phoneTokens(phones)
  return t.length > 0 && t.every((p) => MODEL_PHONES.has(p))
}
