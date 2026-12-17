import type { ReactNode } from 'react'
import { Status } from '../../components/staff'
import { usePermissionCatalog, type Override } from './api'

// Quyền riêng của một người (GRANT/REVOKE) nói bằng lời thường.
export const EFFECT: Record<Override['effect'], string> = { GRANT: 'Cho thêm', REVOKE: 'Chặn' }

const expiry = (iso: string | null) =>
  iso ? `Đến hết ${new Date(iso).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' })}` : 'Không hết hạn'

export function OverrideList({ items, action }: { items: Override[]; action: (o: Override, label: string) => ReactNode }) {
  const catalog = usePermissionCatalog()
  if (items.length === 0) return <p className="text-[14px] text-ink-secondary">Chưa có quyền riêng nào.</p>
  return (
    <ul className="divide-y divide-line rounded-[12px] border border-line">
      {items.map((o) => {
        const label = catalog.data?.find((p) => p.code === o.permission)?.description ?? o.permission
        return (
          <li key={o.permission} className="flex items-center justify-between gap-3 px-3 py-2 text-[14px] text-ink">
            <span className="flex min-w-0 flex-col gap-0.5">
              <span className="break-words font-medium">{label}</span>
              <span className="flex flex-wrap items-center gap-x-3 text-[13px] text-ink-secondary">
                <Status tone={o.effect === 'GRANT' ? 'success' : 'danger'}>{EFFECT[o.effect]}</Status>
                {expiry(o.expiresAt)}
              </span>
            </span>
            {action(o, label)}
          </li>
        )
      })}
    </ul>
  )
}
