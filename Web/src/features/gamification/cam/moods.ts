import celebrate from '../../../assets/cam/cam-celebrate.webp'
import happy from '../../../assets/cam/cam-happy.webp'
import idle from '../../../assets/cam/cam-idle.webp'
import oops from '../../../assets/cam/cam-oops.webp'
import thinking from '../../../assets/cam/cam-thinking.webp'

// Bộ trạng thái cố định của Cam (HV-GAME-11). Màn hình chỉ chọn trạng thái, không biết Cam được vẽ bằng gì.
export const CAM_MOODS = ['idle', 'happy', 'celebrate', 'oops', 'thinking'] as const
export type CamMood = (typeof CAM_MOODS)[number]

// Ảnh tĩnh hôm nay (webp 320px, tách từ ảnh gốc trong assets).
export const CAM_IMAGES: Record<CamMood, string> = { idle, happy, celebrate, oops, thinking }

// Hợp đồng với tệp Rive sau này: state machine "CamState", input số "mood" nhận đúng các giá trị này
// (0..3 khớp Web/rive/cam/scene.rml hiện có; thinking = 4 cần thêm khi dựng lại mascot).
export const CAM_RIVE_MOOD: Record<CamMood, number> = { idle: 0, happy: 1, celebrate: 2, oops: 3, thinking: 4 }

// Nhãn đọc màn hình khi Cam mang nghĩa (mặc định Cam chỉ trang trí, alt rỗng).
export const CAM_MOOD_LABELS: Record<CamMood, string> = {
  idle: 'Cam vẫy chào',
  happy: 'Cam vui mừng',
  celebrate: 'Cam ăn mừng',
  oops: 'Cam động viên',
  thinking: 'Cam đang xem bài',
}
