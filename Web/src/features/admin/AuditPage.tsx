import { useState } from 'react'
import { DataTable, Field, FilterBar, PageHeader, Select, staffIcon } from '../../components/staff'
import { fmtTime } from '../teaching/format'
import { useAuditLogs, useMyPermissions, useStaffOptions, type AuditEntry } from './api'
import { LoadMoreButton } from './staffFields'
import { useDebounced } from './useDebounced'
import { Loading, RetryError } from './ui'

const who = (e: AuditEntry) => e.actorName || e.actorEmail || `#${e.actorId}`
const json = (v: unknown) => (v == null ? 'Không có' : JSON.stringify(v, null, 2))

function Panel({ name, tone, text }: { name: string; tone: string; text: string }) {
  return (
    <section aria-label={name} className={`flex min-w-0 flex-col gap-2 rounded-[12px] border border-line p-4 ${tone}`}>
      <h2 className="text-[14px] font-bold text-ink">{name}</h2>
      <pre className="overflow-x-auto whitespace-pre-wrap break-words text-[13px] text-ink-secondary">{text}</pre>
    </section>
  )
}

// FR-ADM-05: nhật ký thao tác. Chọn một dòng để xem giá trị Trước/Sau.
export function AuditPage() {
  const perms = useMyPermissions()
  // Danh sách nhân sự chỉ đọc được với rbac.manage; không có quyền đó thì nhập mã người thực hiện.
  const canPickActor = !!perms.data?.has('rbac.manage')
  const staff = useStaffOptions(canPickActor)
  const [f, setF] = useState({ actorId: '', targetType: '', targetId: '', from: '', to: '' })
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF((s) => ({ ...s, [k]: e.target.value }))
  const debounced = useDebounced(f)
  const list = useAuditLogs({ ...debounced, targetType: debounced.targetType.trim(), targetId: debounced.targetId.trim(), actorId: debounced.actorId.trim() })
  const rows = list.data?.pages.flatMap((p) => p.data) ?? []
  const [selectedId, setSelectedId] = useState<number>()
  const selected = rows.find((r) => r.id === selectedId)

  return (
    <div className="flex flex-col gap-4">
      <PageHeader title="Nhật ký thao tác" subtitle="Tra cứu thay đổi dữ liệu của nhân sự." />
      <FilterBar>
        {canPickActor ? (
          <Select aria-label="Người thực hiện" value={f.actorId} onChange={set('actorId')} className="w-full md:w-52">
            <option value="">Người thực hiện</option>
            {staff.data?.pages.flatMap((p) => p.data).map((u) => (
              <option key={u.id} value={u.id}>
                {u.displayName} ({u.email})
              </option>
            ))}
          </Select>
        ) : (
          <Field aria-label="Người thực hiện" inputMode="numeric" value={f.actorId} onChange={(e) => setF((s) => ({ ...s, actorId: e.target.value.replace(/\D/g, '') }))} placeholder="Người thực hiện" className="w-full md:w-40" />
        )}
        <Field aria-label="Loại đối tượng" value={f.targetType} onChange={set('targetType')} placeholder="Loại đối tượng" className="w-full md:w-40" />
        <Field aria-label="Mã đối tượng" value={f.targetId} onChange={set('targetId')} placeholder="Mã đối tượng" className="w-full md:w-36" />
        <Field icon={staffIcon.calendar} aria-label="Từ ngày" type="date" value={f.from} onChange={set('from')} className="w-full md:w-44" />
        <Field icon={staffIcon.calendar} aria-label="Đến ngày" type="date" value={f.to} onChange={set('to')} className="w-full md:w-44" />
      </FilterBar>

      {list.isPending ? (
        <Loading />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} />
      ) : (
        <DataTable
          caption="Nhật ký thao tác"
          rows={rows}
          rowKey={(r) => r.id}
          selectedKey={selectedId}
          empty={<p className="font-semibold text-ink-secondary">Chưa có bản ghi nào.</p>}
          columns={[
            {
              key: 'action',
              header: 'Thao tác',
              render: (r) => (
                <button
                  type="button"
                  aria-pressed={r.id === selectedId}
                  onClick={() => setSelectedId(r.id)}
                  className={`min-h-11 md:min-h-8 break-all rounded-[8px] px-2 text-left font-bold text-ink hover:text-brand-strong focus-visible:outline-2 focus-visible:outline-brand`}
                >
                  {r.action}
                </button>
              ),
            },
            { key: 'at', header: 'Thời điểm', width: 'w-40', render: (r) => fmtTime(r.createdAt) },
            { key: 'actor', header: 'Người thực hiện', render: (r) => <span className="break-words">{who(r)}</span> },
            {
              key: 'target',
              header: 'Đối tượng',
              render: (r) => (
                <span className="break-words">
                  {r.targetType} #{r.targetId}
                </span>
              ),
            },
            { key: 'reason', header: 'Lý do', render: (r) => <span className="break-words">{r.reason ?? '—'}</span> },
          ]}
        />
      )}
      {list.hasNextPage && <LoadMoreButton onClick={() => list.fetchNextPage()} busy={list.isFetchingNextPage} />}

      <div className="grid gap-4 md:grid-cols-2">
        <Panel name="Trước" tone="bg-muted" text={selected ? json(selected.before) : 'Chọn một bản ghi để xem giá trị tại thời điểm trước thao tác.'} />
        <Panel name="Sau" tone="bg-surface" text={selected ? json(selected.after) : 'Chọn một bản ghi để xem giá trị sau khi lưu.'} />
      </div>
    </div>
  )
}
