import { toIpa } from '../../pronunciation/ipa'
import { MODEL_PHONES, phoneTokens } from '../../pronunciation/phones'

// D-241, D-242: xem trước cạnh ô chuỗi âm chấm điểm (token IPA espeak, ví dụ h ə l oʊ). Ô vẫn là chuỗi đã lưu thì hiện IPA học viên
// thấy (dựng từ bản CMUdict máy chủ lưu); gõ mới thì kiểm từng âm theo bộ âm của mô hình để người soạn thấy lỗi trước khi lưu.
export function IpaPreview({ id, typed, saved }: { id?: string; typed: string; saved?: { phones: string | null; stressedPhones?: string | null } }) {
  const t = phoneTokens(typed).map((p) => p.replace(/g/g, 'ɡ')) // máy chủ cũng đổi g gõ từ bàn phím thành ɡ
  const bad = t.filter((p) => !MODEL_PHONES.has(p))
  const ipa = saved?.phones && t.join(' ') === saved.phones.normalize('NFC') ? toIpa(saved.phones, saved.stressedPhones) : null
  const text = !t.length
    ? 'Để trống: máy chủ tự lấy chuỗi âm từ từ điển khi lưu'
    : bad.length
      ? `Âm không có trong bộ âm của mô hình: ${bad.join(', ')}`
      : ipa
        ? `IPA học viên thấy: /${ipa}/`
        : `Âm chấm điểm: ${t.join(' · ')}`
  return (
    <p id={id} aria-live="polite" className="text-[13px] font-semibold text-ink">
      {text}
    </p>
  )
}
