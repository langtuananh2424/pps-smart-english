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

// D-236: 39 âm ARPAbet của mô hình; máy chủ chỉ nhận heardAs trong bộ này (token đặc biệt của mô hình gửi null).
export const ARPABET = new Set([
  'AA', 'AE', 'AH', 'AO', 'AW', 'AY', 'B', 'CH', 'D', 'DH', 'EH', 'ER', 'EY', 'F', 'G', 'HH', 'IH', 'IY', 'JH', 'K',
  'L', 'M', 'N', 'NG', 'OW', 'OY', 'P', 'R', 'S', 'SH', 'T', 'TH', 'UH', 'UW', 'V', 'W', 'Y', 'Z', 'ZH',
])

// Tiết kiệm dữ liệu: không tự tải mô hình (hàng trăm MB) khi người dùng chưa bấm micro.
export const saveData = () => !!(navigator as Navigator & { connection?: { saveData?: boolean } }).connection?.saveData
