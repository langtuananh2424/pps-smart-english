import { describe, expect, it } from 'vitest'
import { ipaPerPhone, phoneIpa, toIpa } from './ipa'

// D-241: chuỗi có dấu nhấn lấy đúng như CMUdict đóng gói ở máy chủ.
describe('toIpa', () => {
  it.each([
    ['HH AH L OW', 'HH AH0 L OW1', 'həˈloʊ'],
    ['AH B AW T', 'AH0 B AW1 T', 'əˈbaʊt'],
    ['K AH M P Y UW T ER', 'K AH0 M P Y UW1 T ER0', 'kəmˈpjutɚ'],
    ['T IY CH ER', 'T IY1 CH ER0', 'ˈtitʃɚ'],
    ['W AO T ER', 'W AO1 T ER0', 'ˈwɔtɚ'],
    ['F OW T AH G R AE F', 'F OW1 T AH0 G R AE2 F', 'ˈfoʊtəˌɡræf'],
    ['Y UW N AH V ER S AH T IY', 'Y UW2 N AH0 V ER1 S AH0 T IY0', 'ˌjunəˈvɝsəti'],
    ['IH K S P L EY N', 'IH0 K S P L EY1 N', 'ɪkˈspleɪn'],
    ['EH K S T R AH', 'EH1 K S T R AH0', 'ˈɛkstrə'],
    ['K AE T', 'K AE1 T', 'kæt'],
    ['DH AH', 'DH AH0', 'ðə'],
    ['K AH P', 'K AH1 P', 'kʌp'],
  ])('%s → /%s/', (phones, stressed, ipa) => {
    expect(toIpa(phones, stressed)).toBe(ipa)
  })

  it('đặt dấu nhấn theo từng từ của cụm', () => {
    expect(toIpa('G UH D M AO R N IH NG', 'G UH1 D | M AO1 R N IH0 NG')).toBe('ɡʊd ˈmɔrnɪŋ')
    expect(toIpa('IH N AO R D ER T UW', 'IH0 N | AO1 R D ER0 | T UW1')).toBe('ɪn ˈɔrdɚ tu')
  })

  it('không có dấu nhấn thì bỏ ˈ ˌ, AH/ER đoán theo số âm tiết', () => {
    expect(toIpa('HH AH L OW')).toBe('həloʊ')
    expect(toIpa('K AH P', null)).toBe('kʌp')
    expect(toIpa('B ER D')).toBe('bɝd')
    expect(toIpa('hh ah0 l ow1', null)).toBe('həˈloʊ') // người soạn gõ số dấu nhấn vào ô ARPAbet
  })

  it('chuỗi rỗng hoặc hỏng thì null', () => {
    expect(toIpa(null)).toBeNull()
    expect(toIpa('  ')).toBeNull()
    expect(toIpa('HH XX')).toBeNull()
    expect(toIpa('HH AH0 | | L OW1')).toBeNull()
  })
})

describe('ipaPerPhone', () => {
  it('cùng thứ tự với phones, AH theo dấu nhấn', () => {
    expect(ipaPerPhone('HH AH L OW', 'HH AH0 L OW1')).toEqual(['h', 'ə', 'l', 'oʊ'])
    expect(ipaPerPhone('K AH P', 'K AH1 P')).toEqual(['k', 'ʌ', 'p'])
    expect(ipaPerPhone('G UH D M AO R N IH NG', 'G UH1 D | M AO1 R N IH0 NG')).toHaveLength(9)
  })

  it('stressedPhones lệch số âm thì bỏ qua', () => {
    expect(ipaPerPhone('HH AH L OW', 'K AE1 T')).toEqual(['h', 'ə', 'l', 'oʊ'])
  })

  it('âm lẻ', () => {
    expect(phoneIpa('AH')).toBe('ʌ')
    expect(phoneIpa('NG')).toBe('ŋ')
    expect(phoneIpa('XX')).toBe('XX')
  })
})

// D-242: chuỗi chấm là token IPA espeak; dòng phiên âm vẫn theo CMUdict, ô từng âm hiện token của mô hình.
describe('phones IPA espeak', () => {
  it('có bản CMUdict thì dòng phiên âm dựng từ đó', () => {
    expect(toIpa('ɐ b aʊ t', 'AH0 B AW1 T')).toBe('əˈbaʊt')
    expect(toIpa('ɡ ʊ d m ɔːɹ n ɪ ŋ', 'G UH1 D | M AO1 R N IH0 NG')).toBe('ɡʊd ˈmɔrnɪŋ')
  })

  it('không có bản CMUdict thì ghép thẳng các token; token lạ thì ẩn', () => {
    expect(toIpa('z ɪ z ɪ k s', null)).toBe('zɪzɪks')
    expect(toIpa('z ɪ QQ', null)).toBeNull()
  })

  it('ô từng âm hiện đúng token, kể cả khi bản CMUdict cùng số âm', () => {
    expect(ipaPerPhone('k ɑːɹ', 'K AA1 R')).toEqual(['k', 'ɑːɹ'])
    expect(ipaPerPhone('h ə l oʊ', 'HH AH0 L OW1')).toEqual(['h', 'ə', 'l', 'oʊ'])
    expect(ipaPerPhone('b ʌ ʔ n̩')).toEqual(['b', 'ʌ', 'ʔ', 'n̩'])
    expect(phoneIpa('ɾ')).toBe('ɾ')
  })
})
