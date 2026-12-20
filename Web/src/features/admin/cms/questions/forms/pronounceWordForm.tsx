import { IpaPreview } from '../../IpaPreview'
import { Labeled, smInput } from '../fields'
import type { Obj } from '../types'
import type { EditorProps } from './props'

// D-240: Đọc to từ. D-241: cạnh ô ARPAbet xem trước phiên âm IPA học viên thấy. Chuỗi âm để trống thì máy chủ lấy từ CMUdict (như giải nghĩa từ, D-237). Đổi từ thì bỏ chuỗi âm cũ để máy chủ tra lại.
export function PronounceWordEditor({ draft, patch }: EditorProps) {
  const p = draft.payload
  const set = (next: Obj) => patch({ payload: next })
  // D-241: stressedPhones do máy chủ điền, khớp phones đã lưu; sửa ô chuỗi âm thì bỏ nó (máy chủ tính lại khi lưu).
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
        label="Chuỗi âm chấm điểm (ARPAbet)"
        htmlFor="pronounce-phones"
        hint="Để trống để tự lấy từ CMUdict. Ví dụ: K AE T. Gõ thêm số dấu nhấn như CMUdict (HH AH0 L OW1) thì IPA có dấu nhấn."
      >
        <input
          id="pronounce-phones"
          maxLength={400}
          value={p.phones ?? ''}
          onChange={(e) => {
            const { phones: _old, stressedPhones: _stressed, ...rest } = p
            const v = e.target.value.toUpperCase()
            set(v.trim() ? { ...rest, phones: v } : rest)
          }}
          className={smInput}
        />
      </Labeled>
      <IpaPreview typed={p.phones ?? ''} saved={saved} />
      <p className="text-sm font-semibold text-ink-secondary">
        Học viên bấm micro đọc từ, máy chấm phát âm ngay trên thiết bị. Đạt ngưỡng điểm trong cấu hình (hiện là 80) thì tính là đúng. Dạng này chỉ dùng trong bộ luyện tập.
      </p>
    </div>
  )
}
