import { useState } from 'react'
import { Modal } from '../practice/Modal'
import { WriteError } from '../admin/ui'
import { ApiError } from '../../lib/api'
import { Button, Status } from '../../components/staff'
import { useBulkAssign, useClosedClasses, useMoveMember, useOpenClasses, type BulkRejectedDetails, type ClassRow } from './api'
import { Empty, fmtDate, fmtSlots, isRejected } from './ui'

export interface Student {
  userId: number
  name: string
}
interface Props {
  students: Student[] // một người: xếp lẻ hoặc chuyển lớp; nhiều người: xếp cả nhóm (D-243)
  courseId: number
  fromClass?: { id: number; name: string } // có thì là chuyển lớp (chỉ một người)
  onDone?: (r: { count: number; className: string }) => void // có thì gọi thay onClose khi thành công
  onClose: () => void
}

const free = (c: ClassRow) => Math.max(0, c.capacity - c.activeMembers)

// Figma gv-move, gv-reject: chọn lớp mở cùng khóa; lớp không đủ chỗ hiện nhưng không chọn được; lý do bị từ chối lấy từ máy chủ.
export function PickClassDialog({ students, courseId, fromClass, onDone, onClose }: Props) {
  const q = useOpenClasses(String(courseId))
  const closed = useClosedClasses(String(courseId))
  const move = useMoveMember()
  const bulk = useBulkAssign()
  const [sel, setSel] = useState(0)
  const n = students.length
  const list = (q.data?.pages.flatMap((p) => p.data) ?? []).filter((c) => c.id !== fromClass?.id)
  const target = list.find((c) => c.id === sel)
  const m = n > 1 ? bulk : move
  const done = () => (onDone ? onDone({ count: n, className: target?.name ?? '' }) : onClose())
  const submit = () =>
    n > 1
      ? bulk.mutate({ classId: sel, userIds: students.map((s) => s.userId) }, { onSuccess: done })
      : move.mutate({ userId: students[0].userId, toClassId: sel, fromClassId: fromClass?.id }, { onSuccess: done })
  const names = students.slice(0, 3).map((s) => s.name).join(', ') + (n > 3 ? ` +${n - 3}` : '')
  const title = fromClass ? 'Chuyển lớp' : n > 1 ? `Xếp ${n} học viên vào lớp` : `Xếp ${students[0].name} vào lớp`
  const ok = list.filter((c) => free(c) >= n)
  const lacking = list.filter((c) => free(c) < n)

  return (
    <Modal title={title} locked={m.isPending} onClose={onClose}>
      <p className="mt-2 text-[13px] text-ink-secondary">{names} · chỉ chọn được lớp đang mở thuộc cùng khóa học.</p>
      {q.isPending && <Empty text="Đang tải..." />}
      {q.isError && <WriteError error={q.error} onRetry={() => q.refetch()} />}
      {q.data && list.length === 0 && <Empty text="Khóa này chưa có lớp đang mở nào khác." />}
      <fieldset className="mt-3 flex max-h-72 flex-col gap-2 overflow-y-auto">
        <legend className="sr-only">Lớp có thể xếp</legend>
        {ok.map((c) => (
          <ClassOption key={c.id} c={c} n={n} sel={sel} onSel={setSel} />
        ))}
        {lacking.length > 0 && <p className="mt-1 border-t border-line pt-2 text-xs font-bold text-ink-secondary">Không đủ chỗ</p>}
        {lacking.map((c) => (
          <ClassOption key={c.id} c={c} n={n} sel={sel} onSel={setSel} />
        ))}
      </fieldset>
      {(closed.data?.pages[0]?.data.length ?? 0) > 0 && (
        <div className="mt-3">
          <h3 className="text-[13px] font-bold">Lớp không thể chọn</h3>
          <ul className="mt-1 flex flex-col gap-1 text-[13px] text-ink-secondary">
            {closed.data?.pages[0].data.map((c) => (
              <li key={c.id} className="flex justify-between gap-2">
                <span>{c.name}</span>
                <span>Đã đóng</span>
              </li>
            ))}
          </ul>
        </div>
      )}
      {target && fromClass && (
        <p className="mt-3 text-[13px] text-ink-secondary">
          Trước: {fromClass.name} → Sau: <strong className="text-ink">{target.name}</strong>
        </p>
      )}
      {m.isError &&
        (m.error instanceof ApiError && m.error.code === 'bulk_rejected' ? (
          <BulkRejected error={m.error} />
        ) : isRejected(m.error) ? (
          <div role="alert" className="mt-3 rounded-[8px] bg-danger-bg p-3 text-[13px] font-bold text-danger-fg">
            <p className="font-bold">Xếp lớp bị từ chối</p>
            <p>{(m.error as Error).message}</p>
          </div>
        ) : (
          <WriteError error={m.error} onRetry={submit} />
        ))}
      <div className="mt-5 flex flex-wrap justify-end gap-2">
        <Button onClick={onClose} disabled={m.isPending}>
          Hủy
        </Button>
        <Button variant="primary" onClick={submit} disabled={!sel || m.isPending}>
          {fromClass ? 'Xác nhận chuyển lớp' : 'Xác nhận xếp lớp'}
        </Button>
      </div>
    </Modal>
  )
}

// D-243: toàn bộ hoặc không; báo số chỗ còn trống và từng người bị từ chối kèm lý do.
function BulkRejected({ error }: { error: ApiError }) {
  const d = (error.details ?? {}) as Partial<BulkRejectedDetails>
  return (
    <div role="alert" className="mt-3 rounded-[8px] bg-danger-bg p-3 text-[13px] font-bold text-danger-fg">
      <p className="font-bold">Xếp lớp bị từ chối</p>
      <p>{error.message}</p>
      {d.seatsLeft != null && (
        <p>
          Lớp còn {d.seatsLeft} chỗ, cần {d.requested ?? '?'} chỗ.
        </p>
      )}
      {!!d.rejected?.length && (
        <ul className="mt-1 list-disc pl-5">
          {d.rejected.map((r) => (
            <li key={r.userId}>
              {r.name ?? `#${r.userId}`}: {r.message}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

// Hai dòng: tên + chỗ còn; lịch, giáo viên, ngày học. Thiếu lịch hoặc giáo viên thì tô màu cảnh báo.
function ClassOption({ c, n, sel, onSel }: { c: ClassRow; n: number; sel: number; onSel: (id: number) => void }) {
  const lack = free(c) < n
  const warn = 'text-reward-fg'
  const day = (v: string) => fmtDate(v).replace(/(\d{2})\/(\d{2})\/\d{2}(\d{2})/, '$1/$2/$3')
  return (
    <label
      className={`flex min-h-11 items-start gap-3 rounded-[8px] border px-3 py-2 text-[13px] md:min-h-10 ${lack ? 'border-line opacity-60' : 'cursor-pointer border-line-input has-[:checked]:border-brand has-[:checked]:bg-subtle'}`}
    >
      <input type="radio" name="target" className="mt-0.5 accent-brand" disabled={lack} checked={sel === c.id} onChange={() => onSel(c.id)} />
      <span className="flex min-w-0 flex-1 flex-col gap-0.5">
        <span className="flex items-baseline justify-between gap-2">
          <span className="font-bold">{c.name}</span>
          <span className="shrink-0 text-xs text-ink-secondary">
            còn {free(c)}/{c.capacity}
          </span>
        </span>
        <span className="text-xs text-ink-secondary">
          <span className={c.weeklySlots?.length ? '' : warn}>{fmtSlots(c.weeklySlots)}</span> ·{' '}
          <span className={c.teacher ? '' : warn}>{c.teacher?.displayName ?? 'Chưa phân công GV'}</span> · {day(c.startsOn)} – {day(c.endsOn)}
        </span>
        {lack && <Status tone="danger">{free(c) === 0 ? 'Đầy sĩ số' : `Không đủ chỗ cho ${n} người`}</Status>}
      </span>
    </label>
  )
}
