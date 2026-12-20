import { toIpa } from '../../pronunciation/ipa'

// D-241: xem trước phiên âm IPA học viên sẽ thấy, cạnh ô chuỗi âm ARPAbet. Ô vẫn là chuỗi đã lưu thì dùng bản có dấu nhấn máy chủ
// đã tính; gõ mới thì dựng từ chữ gõ (có số dấu nhấn như HH AH0 L OW1 thì có ˈ ˌ).
const norm = (s: string) => s.trim().replace(/\s+/g, ' ').toUpperCase()

export function IpaPreview({ id, typed, saved }: { id?: string; typed: string; saved?: { phones: string | null; stressedPhones?: string | null } }) {
  const t = norm(typed)
  const text = !t
    ? 'IPA: tự dựng từ CMUdict khi lưu'
    : (() => {
        const ipa = saved?.phones && t === saved.phones ? toIpa(saved.phones, saved.stressedPhones) : toIpa(t)
        return ipa ? `IPA học viên thấy: /${ipa}/` : 'Chuỗi âm chưa hợp lệ nên chưa dựng được IPA'
      })()
  return (
    <p id={id} aria-live="polite" className="text-[13px] font-semibold text-ink">
      {text}
    </p>
  )
}
