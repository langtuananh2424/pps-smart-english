import { CamHint } from '../CamHint'

// Cam gợi ý bài Đọc cho khung thi IELTS (D-222): tự mở một lần, thu gọn và mở lại được; không gắn với câu nào.
export function ForcedHintCam({ hints }: { hints: string[] }) {
  if (hints.length === 0) return null
  return <CamHint hints={hints.map((content, i) => ({ id: i, content }))} openKey={1} reveal={<p className="text-sm font-extrabold text-ink">Phần này có chỗ bạn hay nhầm:</p>} />
}
