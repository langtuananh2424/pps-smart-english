// FR-AI-05, D-236: bộ token của mô hình âm vị (vocab.json của tokenizer Hugging Face, dạng { token: id }).
// Chuỗi âm trong bài là ARPAbet viết hoa, không số dấu nhấn (D-237), nên so khớp không phân biệt hoa thường.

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
  /** "K AE T" → id từng âm; âm lạ ném UnknownPhoneError. */
  idsOf(phones: string): number[]
  /** id → tên hiển thị (viết hoa). */
  nameOf(id: number): string
  /** Token là âm thật, không phải token đặc biệt ([PAD], [UNK], |, <s>...). */
  isPhone(id: number): boolean
}

const BLANK_TOKENS = ['[PAD]', '<pad>']
// Token đặc biệt của tokenizer wav2vec2: trong ngoặc vuông/nhọn, hoặc dấu ngăn từ.
const isSpecial = (token: string) => /^[[<].*[\]>]$/.test(token) || token === '|' || token.trim() === ''

export function parseVocab(raw: unknown): PhoneVocab {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) throw new InvalidVocabError('không phải object')
  const byName = new Map<string, number>()
  const names: string[] = []
  for (const [token, id] of Object.entries(raw as Record<string, unknown>)) {
    if (typeof id !== 'number' || !Number.isInteger(id) || id < 0) throw new InvalidVocabError(`id của "${token}" sai`)
    names[id] = token
    const key = token.toUpperCase()
    if (!byName.has(key)) byName.set(key, id)
  }
  const blank = BLANK_TOKENS.find((t) => byName.has(t.toUpperCase()))
  if (blank === undefined) throw new InvalidVocabError('thiếu token blank [PAD]/<pad>')
  const blankId = byName.get(blank.toUpperCase())!

  return {
    blankId,
    size: names.length,
    idsOf(phones) {
      const parts = phones.trim().split(/\s+/).filter(Boolean)
      if (parts.length === 0) throw new UnknownPhoneError('')
      return parts.map((p) => {
        const id = byName.get(p.toUpperCase())
        if (id === undefined || id === blankId || isSpecial(names[id])) throw new UnknownPhoneError(p)
        return id
      })
    },
    nameOf: (id) => (names[id] ?? '?').toUpperCase(),
    isPhone: (id) => names[id] !== undefined && id !== blankId && !isSpecial(names[id]),
  }
}
