import { PRONUNCIATION } from './config'
import { RecorderError } from './recorder'
import { EngineError } from './protocol'

// FR-AI-05: chữ báo lỗi và màu điểm dùng chung cho popup giải nghĩa (D-173) và câu Đọc to từ trong đề (D-240).

export type PanelError = 'mic_denied' | 'mic_unavailable' | 'model_unavailable' | 'too_short' | 'unknown_phone' | 'failed'

export const ERROR_TEXT: Record<PanelError, string> = {
  mic_denied: 'Bạn chưa cho phép dùng micro. Hãy bật quyền micro cho trang này rồi thử lại.',
  mic_unavailable: 'Không mở được micro. Kiểm tra micro của thiết bị rồi thử lại.',
  model_unavailable: 'Chưa có mô hình chấm phát âm, thử lại sau',
  too_short: 'Chưa nghe rõ, đọc lại nhé',
  unknown_phone: 'Từ này chưa chấm phát âm được.',
  failed: 'Chưa chấm được, thử lại nhé.',
}

/** null = người dùng tự hủy (không báo lỗi). */
export const toPanelError = (e: unknown): PanelError | null => {
  if (e instanceof RecorderError) return e.code === 'cancelled' ? null : e.code
  if (e instanceof EngineError) return e.code
  return 'failed'
}

// Ngưỡng màu chỉ để hiển thị; trong đề, đúng/sai do máy chủ quyết theo cấu hình (mặc định 80, trùng màu xanh).
export const tone = (s: number) =>
  s >= 80 ? 'border-success bg-success-bg text-success-fg' : s >= 50 ? 'border-reward-star bg-reward-bg text-reward-fg' : 'border-danger bg-danger-bg text-danger-fg'
export const scoreText = (s: number) => (s >= 80 ? 'text-success-fg' : s >= 50 ? 'text-reward-fg' : 'text-danger-fg')

// Tiết kiệm dữ liệu: không tự tải mô hình (hàng trăm MB) khi người dùng chưa bấm micro. Chấm trên máy chủ thì không tải gì trước.
export const saveData = () => PRONUNCIATION.runtime === 'browser' && !!(navigator as Navigator & { connection?: { saveData?: boolean } }).connection?.saveData
