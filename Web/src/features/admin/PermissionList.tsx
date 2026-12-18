import { Icon } from '../../components/Icon'
import { staffIcon } from '../../components/staff'
import { usePermissionCatalog } from './api'
import { Loading, RetryError } from './ui'

// Danh sách quyền chỉ xem, hiện bằng mô tả tiếng Việt thay cho mã.
export function PermissionList({ codes, empty }: { codes: string[]; empty: string }) {
  const catalog = usePermissionCatalog()
  if (catalog.isPending) return <Loading />
  if (catalog.isError) return <RetryError error={catalog.error} onRetry={() => catalog.refetch()} />
  const granted = catalog.data.filter((p) => codes.includes(p.code))
  if (granted.length === 0) return <p className="text-[14px] text-ink-secondary">{empty}</p>
  return (
    <ul tabIndex={0} aria-label="Quyền đang bật" className="max-h-[40vh] divide-y divide-line overflow-y-auto rounded-[12px] border border-line">
      {granted.map((p) => (
        <li key={p.code} className="flex items-start gap-2.5 px-3 py-2.5 text-[14px] font-medium text-ink">
          <Icon src={staffIcon.check} size={16} className="mt-0.5 text-success-fg" />
          <span className="min-w-0 break-words">{p.description}</span>
        </li>
      ))}
    </ul>
  )
}
