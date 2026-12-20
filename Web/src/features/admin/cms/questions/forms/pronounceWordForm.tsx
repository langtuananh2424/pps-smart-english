import { IpaPreview } from '../../IpaPreview'
import { Labeled, smInput } from '../fields'
import type { Obj } from '../types'
import type { EditorProps } from './props'

// D-240: Đọc to từ. D-241, D-242: cạnh ô chuỗi âm (token IPA espeak) xem trước phiên âm học viên thấy. Chuỗi âm để trống thì máy chủ lấy từ từ điển (như giải nghĩa từ). Đổi từ thì bỏ chuỗi âm cũ để máy chủ tra lại.
export function PronounceWordEditor({ draft, patch }: EditorProps) {
  const p = draft.payload
  const set = (next: Obj) => patch({ payload: next })
  // D-241: stressedPhones do máy chủ điền theo CMUdict của từ; sửa ô chuỗi âm thì bỏ nó (máy chủ tính lại khi lưu).
  const saved = typeof p.phones === 'string' && typeof p.stressedPhones === 'string' ? { phones: p.phones, stressedPhones: p.stressedPhones } : undefined
  return (
    <div className="flex flex-col gap-3">
      <Labeled label="Từ cần đọc" htmlFor="pronounce-word" hint="Từ hoặc cụm ngắn, tối đa 100 ký tự.">
        <input
          id="pronounce-word"
          lang="en"
          maxLength={100}
          value={p.word ?? ''}
          onChange={(e) => {
            const { phones: _old, stressedPhones: _stressed, ...rest } = p
            set({ ...rest, word: e.target.value })
          }}
          className={smInput}
        />
      </Labeled>
      <Labeled
        label="Chuỗi âm chấm điểm (IPA)"
        htmlFor="pronounce-phones"
        hint="Để trống để tự lấy từ từ điển. Âm IPA giọng Mỹ theo espeak, cách nhau dấu cách. Ví dụ: k æ t, h ə l oʊ."
      >
        <input
          id="pronounce-phones"
          maxLength={400}
          value={p.phones ?? ''}
          onChange={(e) => {
            const { phones: _old, stressedPhones: _stressed, ...rest } = p
            const v = e.target.value
            set(v.trim() ? { ...rest, phones: v } : rest)
          }}
          className={smInput}
        />
      </Labeled>
      <IpaPreview typed={p.phones ?? ''} saved={saved} />
      <p className="text-sm font-semibold text-ink-secondary">
        Học viên bấm micro đọc từ, máy chủ chấm phát âm và trả điểm từng âm. Đạt ngưỡng điểm trong cấu hình (hiện là 80) thì tính là đúng. Dạng này chỉ dùng trong bộ luyện tập.
      </p>
    </div>
  )
}
