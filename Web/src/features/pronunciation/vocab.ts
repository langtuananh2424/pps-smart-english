// FR-AI-05: bộ token của mô hình âm vị (vocab.json của tokenizer Hugging Face, dạng { token: id }). D-242: token IPA espeak
// ("oʊ", "ɑːɹ") so khớp đúng từng ký tự sau khi đưa về NFC; tên âm giữ nguyên như vocab. Không khớp thì thử chữ hoa, để mô hình
// ARPAbet cũ (Charsiu, D-236) vẫn chạy được.

export class UnknownPhoneError extends Error {
  constructor(readonly phone: string) {
    super(`Âm "${phone}" không có trong bộ token của mô hình`)
    this.name = 'UnknownPhoneError'
  }
}

export class InvalidVocabError extends Error {
  constructor(reason: string) {
    super(`vocab.json không hợp lệ: ${reason}`)
    this.name = 'InvalidVocabError'
  }
}

export interface PhoneVocab {
  /** Token blank của CTC. */
  readonly blankId: number
  /** Số token (= V tối thiểu của logits). */
  readonly size: number
  /** "k æ t" → id từng âm; âm lạ ném UnknownPhoneError. */
  idsOf(phones: string): number[]
  /** id → tên token như trong vocab. */
  nameOf(id: number): string
  /** Token là âm thật, không phải token đặc biệt ([PAD], [UNK], |, <s>...). */
  isPhone(id: number): boolean
}

const BLANK_TOKENS = ['[PAD]', '<pad>']
// Token đặc biệt của tokenizer wav2vec2: trong ngoặc vuông/nhọn, hoặc dấu ngăn từ.
const isSpecial = (token: string) => /^[[<].*[\]>]$/.test(token) || token === '|' || token.trim() === ''

export function parseVocab(raw: unknown): PhoneVocab {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) throw new InvalidVocabError('không phải object')
  const exact = new Map<string, number>()
  const upper = new Map<string, number>()
  const names: string[] = []
  for (const [token, id] of Object.entries(raw as Record<string, unknown>)) {
    if (typeof id !== 'number' || !Number.isInteger(id) || id < 0) throw new InvalidVocabError(`id của "${token}" sai`)
    names[id] = token
    const key = token.normalize('NFC')
    if (!exact.has(key)) exact.set(key, id)
    if (!upper.has(key.toUpperCase())) upper.set(key.toUpperCase(), id)
  }
  const lookup = (p: string) => {
    const key = p.normalize('NFC')
    return exact.get(key) ?? upper.get(key.toUpperCase())
  }
  const blank = BLANK_TOKENS.find((t) => lookup(t) !== undefined)
  if (blank === undefined) throw new InvalidVocabError('thiếu token blank [PAD]/<pad>')
  const blankId = lookup(blank)!

  return {
    blankId,
    size: names.length,
    idsOf(phones) {
      const parts = phones.trim().split(/\s+/).filter(Boolean)
      if (parts.length === 0) throw new UnknownPhoneError('')
      return parts.map((p) => {
        const id = lookup(p)
        if (id === undefined || id === blankId || isSpecial(names[id])) throw new UnknownPhoneError(p)
        return id
      })
    },
    nameOf: (id) => names[id] ?? '?',
    isPhone: (id) => names[id] !== undefined && id !== blankId && !isSpecial(names[id]),
  }
}
