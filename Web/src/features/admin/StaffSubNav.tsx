import { useLocation } from 'react-router'
import { SubNav } from '../../components/staff'
import { useMyPermissions } from './api'
import { staffGroups } from './menu'

// Tab con của nhóm đang mở, đặt đầu panel của cả ba khung (quản trị, giáo vụ, giảng dạy).
// Chỉ hiện mục có quyền; ẩn khi nhóm chỉ còn một mục.
export function StaffSubNav() {
  const { pathname } = useLocation()
  const perms = useMyPermissions().data
  if (!perms) return null
  const group = staffGroups(perms).find((g) => g.match(pathname))
  if (!group || group.items.length < 2) return null
  return <SubNav label={group.label} items={group.items.map((i) => ({ to: i.to, label: i.tab, match: i.match }))} />
}
