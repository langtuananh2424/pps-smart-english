import { Card } from '../../components/staff'
import { usePermissionCatalog, type PermissionDef } from './api'
import { Loading, RetryError } from './ui'

const BOX = 'size-4 shrink-0 accent-brand-strong'

// Bảng chọn quyền theo module: hàng nhóm (checkbox nhóm + n/m), mỗi quyền một hàng.
export function PermissionMatrix({ selected, onToggle }: { selected: Set<string>; onToggle: (code: string) => void }) {
  const q = usePermissionCatalog()
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />

  const groups = new Map<string, PermissionDef[]>()
  for (const p of q.data) groups.set(p.module, [...(groups.get(p.module) ?? []), p])

  return (
    <Card title="Quyền theo module" className="overflow-hidden [&>div]:p-0">
      <table className="w-full text-left">
        <caption className="sr-only">Quyền theo module</caption>
        {[...groups].map(([m, list]) => {
          const on = list.filter((p) => selected.has(p.code))
          const all = on.length === list.length
          // Bật cả nhóm thì chỉ lật các quyền chưa bật; đã bật hết thì lật hết để tắt.
          const toggleGroup = () => list.filter((p) => selected.has(p.code) === all).forEach((p) => onToggle(p.code))
          return (
            <tbody key={m}>
              <tr className="h-10 bg-muted">
                <th colSpan={2} scope="colgroup" className="px-3 text-[13px] font-bold text-ink">
                  <label className="flex min-h-11 items-center gap-3 md:min-h-10">
                    <input
                      type="checkbox"
                      className={BOX}
                      aria-label={`Nhóm ${m}`}
                      checked={all}
                      ref={(el) => {
                        if (el) el.indeterminate = on.length > 0 && !all
                      }}
                      onChange={toggleGroup}
                    />
                    {m}
                    <span className="font-normal text-ink-muted">
                      {on.length}/{list.length}
                    </span>
                  </label>
                </th>
              </tr>
              {list.map((p) => (
                <tr key={p.code} className="border-t border-line">
                  <td className="px-3 text-[13px] text-ink">
                    <label className="flex min-h-11 items-center gap-3 md:min-h-10">
                      <input type="checkbox" className={BOX} aria-label={p.code} checked={selected.has(p.code)} onChange={() => onToggle(p.code)} />
                      <span className="min-w-0 break-words">{p.description}</span>
                    </label>
                  </td>
                  <td className="whitespace-nowrap px-3 text-right text-xs text-ink-muted hidden md:table-cell">{p.code}</td>
                </tr>
              ))}
            </tbody>
          )
        })}
      </table>
    </Card>
  )
}

export const toggled = (s: Set<string>, code: string) => {
  const n = new Set(s)
  if (!n.delete(code)) n.add(code)
  return n
}
