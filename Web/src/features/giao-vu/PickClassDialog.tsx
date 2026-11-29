import { useState } from 'react'
import { Modal } from '../practice/Modal'
import { WriteError } from '../admin/ui'
import { btnOutline, btnPrimary, Pill } from '../teaching/ui'
import { useClosedClasses, useMoveMember, useOpenClasses } from './api'
import { Empty, isFull, isRejected } from './ui'

interface Props {
  userId: number
  courseId: number
  studentName: string
  fromClass?: { id: number; name: string } // có thì là chuyển lớp
  onClose: () => void
}

// Figma gv-move, gv-reject: chọn lớp mở cùng khóa; lớp đầy hiện nhưng không chọn được; lý do bị từ chối lấy từ máy chủ.
export function PickClassDialog({ userId, courseId, studentName, fromClass, onClose }: Props) {
  const q = useOpenClasses(String(courseId))
  const closed = useClosedClasses(String(courseId))
  const move = useMoveMember()
  const [sel, setSel] = useState(0)
  const list = (q.data?.pages.flatMap((p) => p.data) ?? []).filter((c) => c.id !== fromClass?.id)
  const target = list.find((c) => c.id === sel)
  const submit = () => move.mutate({ userId, toClassId: sel, fromClassId: fromClass?.id }, { onSuccess: onClose })

  return (
    <Modal title={fromClass ? 'Chuyển lớp' : 'Xếp học viên vào lớp'} locked={move.isPending} onClose={onClose}>
      <p className="mt-2 font-semibold text-ink-secondary">{studentName} · chỉ chọn được lớp đang mở thuộc cùng khóa học.</p>
      {q.isPending && <Empty text="Đang tải..." />}
      {q.isError && <WriteError error={q.error} onRetry={() => q.refetch()} />}
      {q.data && list.length === 0 && <Empty text="Khóa này chưa có lớp đang mở nào khác." />}
      <fieldset className="mt-3 flex max-h-72 flex-col gap-2 overflow-y-auto">
        <legend className="sr-only">Lớp có thể xếp</legend>
        {list.map((c) => (
          <label
            key={c.id}
            className={`flex min-h-12 items-center gap-3 rounded-md border-[1.5px] px-4 py-2 font-extrabold ${isFull(c) ? 'border-line opacity-60' : 'cursor-pointer border-line-brand has-[:checked]:border-brand has-[:checked]:bg-brand-soft'}`}
          >
            <input type="radio" name="target" className="accent-brand" disabled={isFull(c)} checked={sel === c.id} onChange={() => setSel(c.id)} />
            <span className="flex-1">{c.name}</span>
            <span className="text-sm text-ink-secondary">
              {c.activeMembers}/{c.capacity}
            </span>
            {isFull(c) && <Pill danger>Đầy sĩ số</Pill>}
          </label>
        ))}
      </fieldset>
      {(closed.data?.pages[0]?.data.length ?? 0) > 0 && (
        <div className="mt-3">
          <h3 className="font-black">Lớp không thể chọn</h3>
          <ul className="mt-1 flex flex-col gap-1 font-semibold text-ink-secondary">
            {closed.data?.pages[0].data.map((c) => (
              <li key={c.id} className="flex justify-between gap-2">
                <span>{c.name}</span>
                <span>Đã đóng</span>
              </li>
            ))}
          </ul>
        </div>
      )}
      {target && (
        <p className="mt-3 font-semibold text-ink-secondary">
          Trước: {fromClass?.name ?? 'Chưa có lớp'} → Sau: <strong className="text-ink">{target.name}</strong>
        </p>
      )}
      {move.isError &&
        (isRejected(move.error) ? (
          <div role="alert" className="mt-3 rounded-md bg-danger-bg p-3 font-bold text-danger-fg">
            <p className="font-black">Xếp lớp bị từ chối</p>
            <p>{(move.error as Error).message}</p>
          </div>
        ) : (
          <WriteError error={move.error} onRetry={submit} />
        ))}
      <div className="mt-5 flex flex-wrap justify-end gap-2">
        <button type="button" onClick={onClose} disabled={move.isPending} className={btnOutline}>
          Hủy
        </button>
        <button type="button" onClick={submit} disabled={!sel || move.isPending} className={btnPrimary}>
          {fromClass ? 'Xác nhận chuyển lớp' : 'Xác nhận xếp lớp'}
        </button>
      </div>
    </Modal>
  )
}
