import { InvalidVocabError, parseVocab, UnknownPhoneError } from './vocab'

// Dạng vocab.json của tokenizer Hugging Face (token → id), có token đặc biệt như Charsiu.
const raw = { '[PAD]': 0, '[UNK]': 1, '|': 2, K: 3, AE: 4, T: 5, s: 6 }

describe('vocab', () => {
  test('tìm blank [PAD] và kích thước', () => {
    const v = parseVocab(raw)
    expect(v.blankId).toBe(0)
    expect(v.size).toBe(7)
  })

  test('blank viết <pad> cũng nhận', () => {
    expect(parseVocab({ '<s>': 0, '<pad>': 1, K: 2 }).blankId).toBe(1)
  })

  test('chuỗi âm → id, không phân biệt hoa thường, bỏ khoảng trắng thừa', () => {
    const v = parseVocab(raw)
    expect(v.idsOf('K AE T')).toEqual([3, 4, 5])
    expect(v.idsOf('  k   ae t ')).toEqual([3, 4, 5])
    expect(v.idsOf('S')).toEqual([6])
  })

  test('âm lạ, token đặc biệt hoặc chuỗi rỗng ném UnknownPhoneError', () => {
    const v = parseVocab(raw)
    expect(() => v.idsOf('K ZZ')).toThrow(UnknownPhoneError)
    expect(() => v.idsOf('K [UNK]')).toThrow(UnknownPhoneError)
    expect(() => v.idsOf('[PAD]')).toThrow(UnknownPhoneError)
    expect(() => v.idsOf('   ')).toThrow(UnknownPhoneError)
    try {
      v.idsOf('K ZZ')
    } catch (e) {
      expect((e as UnknownPhoneError).phone).toBe('ZZ')
    }
  })

  test('id → tên như trong vocab; token đặc biệt không phải âm', () => {
    const v = parseVocab(raw)
    expect(v.nameOf(4)).toBe('AE')
    expect(v.nameOf(6)).toBe('s')
    expect(v.isPhone(4)).toBe(true)
    expect(v.isPhone(0)).toBe(false)
    expect(v.isPhone(1)).toBe(false)
    expect(v.isPhone(2)).toBe(false)
    expect(v.isPhone(99)).toBe(false)
  })

  test('vocab hỏng ném InvalidVocabError', () => {
    expect(() => parseVocab(null)).toThrow(InvalidVocabError)
    expect(() => parseVocab(['K'])).toThrow(InvalidVocabError)
    expect(() => parseVocab({ K: 'x' })).toThrow(InvalidVocabError)
    expect(() => parseVocab({ K: 1, AE: 2 })).toThrow(InvalidVocabError) // thiếu blank
  })

  // D-242: vocab của lv-60 espeak có token IPA nhiều ký tự và có cả chữ hoa lẫn thường của tiếng khác
  test('token IPA khớp đúng từng ký tự, đưa về NFC', () => {
    const v = parseVocab({ '<pad>': 0, h: 1, ə: 2, l: 3, oʊ: 4, 'n̩': 5, 'ɑːɹ': 6, ɑː: 7, ɹ: 8, H: 9 })
    expect(v.idsOf('h ə l oʊ')).toEqual([1, 2, 3, 4])
    expect(v.idsOf('ɑːɹ')).toEqual([6])
    expect(v.idsOf('ɑː ɹ')).toEqual([7, 8])
    expect(v.idsOf('n\u0329')).toEqual([5])
    expect(v.idsOf('H')).toEqual([9]) // có đúng chữ hoa thì không lấy nhầm chữ thường
    expect(v.nameOf(2)).toBe('ə')
    expect(() => v.idsOf('ʌ')).toThrow(UnknownPhoneError)
  })
})
