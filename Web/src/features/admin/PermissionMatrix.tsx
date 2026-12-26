import { usePermissionCatalog, type PermissionDef } from './api'
import { Loading, RetryError } from './ui'

const BOX = 'size-4 shrink-0 accent-brand-strong'

// Tên hiển thị của nhóm quyền; nhóm mới chưa có tên thì hiện mã.
const MODULE_NAME: Record<string, string> = {
  cms: 'Nội dung khóa học',
  commerce: 'Bán hàng',
  exercise: 'Bài tập',
  class: 'Lớp học',
  student: 'Học viên',
  support: 'Hỗ trợ',
  report: 'Báo cáo',
  rbac: 'Phân quyền',
  user: 'Tài khoản',
  audit: 'Nhật ký',
  learn: 'Khu học viên',
  placement: 'Kiểm tra đầu vào',
}

// Chọn quyền theo module: mỗi nhóm một khung (checkbox nhóm + n/m), mỗi quyền một hàng.
export function PermissionMatrix({ selected, onToggle }: { selected: Set<string>; onToggle: (code: string) => void }) {
  const q = usePermissionCatalog()
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />

  const groups = new Map<string, PermissionDef[]>()
  for (const p of q.data) groups.set(p.module, [...(groups.get(p.module) ?? []), p])

  return (
    <section aria-label="Quyền theo nhóm" className="flex flex-col gap-2">
      <h3 className="text-[15px] font-bold text-ink">Quyền ({selected.size} đang bật)</h3>
      {/* Từ md hai cột, từ lg ba cột, cuộn bên trong để nút Lưu luôn thấy. Dưới md cuộn cả hộp thoại. */}
      <div className="md:max-h-[50vh] md:overflow-y-auto">
        <div className="gap-3 md:columns-2 lg:columns-3">
          {[...groups].map(([m, list]) => {
            const name = MODULE_NAME[m] ?? m
            const on = list.filter((p) => selected.has(p.code))
            const all = on.length === list.length
            // Bật cả nhóm thì chỉ lật các quyền chưa bật; đã bật hết thì lật hết để tắt.
            const toggleGroup = () => list.filter((p) => selected.has(p.code) === all).forEach((p) => onToggle(p.code))
            return (
              <div key={m} className="mb-3 break-inside-avoid overflow-hidden rounded-[12px] border border-line">
                <label className="flex min-h-11 cursor-pointer items-center gap-3 bg-muted px-3 text-[13px] font-bold text-ink md:min-h-9">
                  <input
                    type="checkbox"
                    className={BOX}
                    aria-label={`Nhóm ${name}`}
                    checked={all}
                    ref={(el) => {
                      if (el) el.indeterminate = on.length > 0 && !all
                    }}
                    onChange={toggleGroup}
                  />
                  {name}
                  <span className="font-normal text-ink-muted">
                    {on.length}/{list.length}
                  </span>
                </label>
                {list.map((p) => (
                  <label key={p.code} title={p.code} className="flex min-h-11 cursor-pointer items-center gap-3 border-t border-line px-3 py-1.5 text-[14px] text-ink hover:bg-page md:min-h-9">
                    <input type="checkbox" className={BOX} aria-label={p.code} checked={selected.has(p.code)} onChange={() => onToggle(p.code)} />
                    <span className="min-w-0 break-words">{p.description}</span>
                  </label>
                ))}
              </div>
            )
          })}
        </div>
      </div>
    </section>
  )
}

export const toggled = (s: Set<string>, code: string) => {
  const n = new Set(s)
  if (!n.delete(code)) n.add(code)
  return n
}
