import { Navigate, useParams } from 'react-router'
import { classPath } from './ui'
import type { DialogName } from './useDialogParam'

// Đường dẫn cũ của trang sửa/phân công/kèm/lịch sử: chuyển sang trang chi tiết lớp mở hộp thoại tương ứng.
export function RedirectToDialog({ mo }: { mo: DialogName }) {
  const { id, userId } = useParams()
  return <Navigate replace to={`${classPath(Number(id) || 0)}?mo=${mo}${userId ? `&hv=${userId}` : ''}`} />
}
