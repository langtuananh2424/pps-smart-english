import { isModelPhones, phoneTokens } from './phones'

// D-241: phiên âm IPA giọng Mỹ để học viên đọc (/həˈloʊ/). Nguồn là chuỗi có số dấu nhấn CMUdict, các từ cách nhau " | "
// ("HH AH0 L OW1 | W ER1 L D"). D-242: phần chấm dùng token IPA espeak ("h ə l oʊ"); từ không có trong CMUdict thì hiện thẳng các
// token đó (không có dấu nhấn). Chuỗi ARPAbet cũ (bài nộp trước D-242) vẫn đọc được.

const CONSONANTS: Record<string, string> = {
  B: 'b', CH: 'tʃ', D: 'd', DH: 'ð', F: 'f', G: 'ɡ', HH: 'h', JH: 'dʒ', K: 'k', L: 'l', M: 'm', N: 'n', NG: 'ŋ', P: 'p',
  R: 'r', S: 's', SH: 'ʃ', T: 't', TH: 'θ', V: 'v', W: 'w', Y: 'j', Z: 'z', ZH: 'ʒ',
}

const VOWELS: Record<string, string> = {
  AA: 'ɑ', AE: 'æ', AO: 'ɔ', AW: 'aʊ', AY: 'aɪ', EH: 'ɛ', EY: 'eɪ', IH: 'ɪ', IY: 'i', OW: 'oʊ', OY: 'ɔɪ', UH: 'ʊ', UW: 'u',
}

// AH và ER đổi chất âm theo dấu nhấn: cup /kʌp/ nhưng about /əˈbaʊt/, bird /bɝd/ nhưng teacher /ˈtitʃɚ/.
const REDUCED: Record<string, [stressed: string, unstressed: string]> = { AH: ['ʌ', 'ə'], ER: ['ɝ', 'ɚ'] }

// Phụ âm đầu âm tiết hợp lệ trong tiếng Anh, để đặt dấu nhấn trước cả cụm (computer → kəmˈpjutɚ, explain → ɪkˈspleɪn).
const ONSETS = new Set([
  'P R', 'P L', 'B R', 'B L', 'T R', 'D R', 'K R', 'K L', 'G R', 'G L', 'F R', 'F L', 'TH R', 'SH R',
  'S P', 'S T', 'S K', 'S M', 'S N', 'S L', 'S W', 'S F', 'K W', 'G W', 'T W', 'D W', 'TH W',
  'P Y', 'B Y', 'K Y', 'G Y', 'F Y', 'V Y', 'M Y', 'HH Y',
  'S P R', 'S P L', 'S T R', 'S K R', 'S K W', 'S K Y', 'S P Y',
])

type Phone = { base: string; stress: '0' | '1' | '2' | null }

const parse = (token: string): Phone | null => {
  const m = /^([A-Z]+)([012])?$/.exec(token.toUpperCase())
  if (!m || !(m[1] in CONSONANTS || m[1] in VOWELS || m[1] in REDUCED)) return null
  return { base: m[1], stress: (m[2] as Phone['stress']) ?? null }
}

const isVowel = (p: Phone) => p.base in VOWELS || p.base in REDUCED

const legalOnset = (cluster: Phone[]) => cluster.length === 0 || (cluster.length === 1 ? cluster[0].base !== 'NG' : ONSETS.has(cluster.map((p) => p.base).join(' ')))

/** Ký hiệu IPA của từng âm, không dấu nhấn. stressKnown=false: từ không có số dấu nhấn, AH/ER đoán theo số âm tiết. */
function symbols(word: Phone[]): string[] {
  const vowels = word.filter(isVowel)
  const stressKnown = vowels.some((v) => v.stress !== null)
  return word.map((p) => {
    const reduced = REDUCED[p.base]
    if (reduced) {
      // không biết dấu nhấn: từ một âm tiết thì đọc nhấn (cup /kʌp/), nhiều âm tiết thì đoán là âm yếu
      const stressed = stressKnown ? p.stress === '1' || p.stress === '2' : vowels.length === 1
      return stressed ? reduced[0] : reduced[1]
    }
    return VOWELS[p.base] ?? CONSONANTS[p.base]
  })
}

/** IPA một từ: dấu ˈ ˌ đặt trước phụ âm đầu của âm tiết được nhấn; từ một âm tiết không ghi dấu nhấn (cat /kæt/). */
function wordToIpa(word: Phone[]): string {
  const sym = symbols(word)
  const vowelAt = word.flatMap((p, i) => (isVowel(p) ? [i] : []))
  if (vowelAt.length < 2) return sym.join('')
  const marks = new Map<number, string>()
  vowelAt.forEach((v, k) => {
    const s = word[v].stress
    if (s !== '1' && s !== '2') return
    let start = k === 0 ? 0 : vowelAt[k - 1] + 1
    // phụ âm giữa hai nguyên âm: lấy cụm dài nhất ở cuối còn là phụ âm đầu hợp lệ
    while (start < v && k > 0 && !legalOnset(word.slice(start, v))) start++
    marks.set(start, s === '1' ? 'ˈ' : 'ˌ')
  })
  return sym.map((x, i) => (marks.get(i) ?? '') + x).join('')
}

const words = (source: string): Phone[][] | null => {
  const out: Phone[][] = []
  for (const chunk of source.split('|')) {
    const tokens = chunk.trim().split(/\s+/).filter(Boolean)
    if (!tokens.length) return null
    const phones = tokens.map(parse)
    if (phones.some((p) => !p)) return null
    out.push(phones as Phone[])
  }
  return out
}

/**
 * Phiên âm IPA không kèm dấu gạch chéo ("həˈloʊ", "ɡʊd ˈmɔrnɪŋ"). stressedPhones ưu tiên; không có thì dựng từ phones (không dấu
 * nhấn). Chuỗi hỏng thì null để giao diện ẩn dòng phiên âm thay vì hiện sai.
 */
export function toIpa(phones: string | null | undefined, stressedPhones?: string | null): string | null {
  const source = stressedPhones?.trim() || phones?.trim()
  if (!source) return null
  const ws = words(source)
  if (ws) return ws.map(wordToIpa).join(' ')
  return phones && isModelPhones(phones) ? phoneTokens(phones).join('') : null
}

/**
 * IPA từng âm, cùng thứ tự với phones (để hiện ô điểm từng âm). Có stressedPhones khớp phones thì AH/ER đúng chất âm theo dấu nhấn;
 * không thì như toIpa không dấu nhấn.
 */
export function ipaPerPhone(phones: string, stressedPhones?: string | null): string[] {
  const plain = phoneTokens(phones)
  const arpabet = words(phones)
  if (!arpabet) return plain.map(phoneIpa) // D-242: token IPA của mô hình, hiện nguyên
  const fromStressed = stressedPhones ? words(stressedPhones) : null
  const ws = fromStressed && fromStressed.flat().length === plain.length ? fromStressed : arpabet
  return ws.flatMap(symbols)
}

/** IPA của một âm đứng riêng (âm máy nghe được, không biết dấu nhấn): AH → ʌ, ER → ɝ. Token IPA (D-242) và âm lạ giữ nguyên. */
export function phoneIpa(phone: string): string {
  const p = parse(phone)
  if (!p) return phone
  return REDUCED[p.base]?.[0] ?? VOWELS[p.base] ?? CONSONANTS[p.base]
}
