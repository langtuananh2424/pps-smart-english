import catalog from './questionTypes.generated.json'

// Danh mục dạng câu: nguồn duy nhất là tệp JSON do backend sinh (D-193); đừng khai báo nhãn ở nơi khác.
// Union khai báo tay để kiểu hẹp; questionTypes.test.ts khẳng định khớp JSON.
export const QUESTION_TYPE_CODES = [
  'REWRITE', 'PICK_IN_TEXT', 'FIX_ERROR', 'ORDER',
  'CHOICE_ONE', 'CHOICE_MANY', 'TRUE_FALSE', 'GAP_FILL', 'MATCH',
  'WRITING', 'SPEAKING', 'SPEAKING_REFLEX', 'PRONOUNCE_WORD', 'REFLEX_CLIP',
] as const
export type QuestionType = (typeof QUESTION_TYPE_CODES)[number]
export type Family = 'GRAMMAR' | 'CHOICE_FILL' | 'VOCABULARY' | 'LISTENING' | 'WRITING' | 'SPEAKING' | 'IELTS'

export interface TypeInfo {
  code: string
  label: string
  ieltsName: string | null
  family: string
  autoGraded: boolean
  importTemplate: boolean
  paste: boolean
  variants?: readonly { code: string; label: string; values: readonly string[]; family?: string; layout?: string | null }[]
}

export const TYPES: readonly TypeInfo[] = catalog.types
// Nhóm theo thứ tự backend quy định.
export const FAMILIES = catalog.families as readonly { code: Family; label: string }[]

const byCode = new Map(TYPES.map((t) => [t.code, t]))
const familyName = new Map(FAMILIES.map((f) => [f.code as string, f.label]))

// Mã lạ (dữ liệu cũ, backend mới hơn web) hiện nguyên mã thay vì vỡ giao diện.
export const speakingVariantList = byCode.get('SPEAKING')?.variants ?? []
export const speakingVariant = (code?: string | null) => speakingVariantList.find((v) => v.code === code)
// Câu nói có biến thể (nghe rồi ghi âm, Video phản xạ) hiện nhãn của biến thể.
export const labelOf = (code: string, variant?: string | null) => (code === 'SPEAKING' && speakingVariant(variant)?.label) || (byCode.get(code)?.label ?? code)
export const ieltsNameOf = (code: string) => byCode.get(code)?.ieltsName ?? null
export const familyOf = (code: string) => (byCode.get(code)?.family ?? null) as Family | null
export const familyLabel = (f: string) => familyName.get(f) ?? f
export const usesChoices = (type: string) => type === 'CHOICE_ONE' || type === 'CHOICE_MANY'
export const trueFalseVariants = byCode.get('TRUE_FALSE')?.variants ?? []
const gapFillVariants = byCode.get('GAP_FILL')?.variants ?? []
export const gapFillVariantList = gapFillVariants
// MATCH: biến thể chỉ có ở Cách B (chọn mục từ danh sách chung của nhóm), đều thuộc khung IELTS.
export const matchVariantList = byCode.get('MATCH')?.variants ?? []
export const matchVariant = (code?: string | null) => matchVariantList.find((v) => v.code === code)
// Câu cần audio (chép chính tả) hoặc thuộc khung IELTS theo biến thể; GAP_FILL không biến thể là dạng thường.
export const gapFillVariant = (code?: string | null) => gapFillVariants.find((v) => v.code === code)
export const trueFalseValues = (variant?: string | null) =>
  trueFalseVariants.find((v) => v.code === (variant ?? 'TF'))?.values ?? []
// Dạng không rõ coi là tự chấm (không chặn chọn kỹ năng).
export const isAutoGraded = (code: string) => byCode.get(code)?.autoGraded ?? true
// CMS: nhãn Việt, IELTS kèm tên gốc khi khác nhãn, ví dụ "Nối tiêu đề với đoạn (Matching headings)".
export const cmsLabelOf = (code: string) => {
  const t = byCode.get(code)
  return !t ? code : t.ieltsName && t.ieltsName !== t.label ? `${t.label} (${t.ieltsName})` : t.label
}
export const importTemplateTypes = () => TYPES.filter((t) => t.importTemplate)
export const pasteTypes = () => TYPES.filter((t) => t.paste)
