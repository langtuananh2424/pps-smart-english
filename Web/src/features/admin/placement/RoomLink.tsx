import { isRoomUrl } from './roomUrl'

// Chỉ link https mới thành liên kết; giá trị lạ từ máy chủ hiện dạng chữ.
export const RoomLink = ({ url }: { url: string }) =>
  isRoomUrl(url) ? (
    <a href={url} target="_blank" rel="noopener noreferrer" className="break-all font-bold text-brand-strong underline">{url}</a>
  ) : (
    <span className="break-all">{url}</span>
  )
