import type { Details } from '../util'
import type { Draft, GrammarElement, GroupView, Obj } from '../types'

export interface EditorProps {
  draft: Draft
  patch: (p: Partial<Draft>) => void
  errors: Details
  elements: GrammarElement[]
  // Layout của nhóm đang chọn (D-154); các dạng IELTS/nghe điền lấy chỗ trống và lựa chọn từ đây.
  layout: Obj | null
  // Bộ thuộc khóa IELTS: mới được chọn biến thể IELTS của GAP_FILL (D-161).
  ielts?: boolean
  // Nhóm đang chọn: Clip phản xạ (D-247) phát video của nhóm để đặt mốc dừng.
  group?: GroupView | null
}
